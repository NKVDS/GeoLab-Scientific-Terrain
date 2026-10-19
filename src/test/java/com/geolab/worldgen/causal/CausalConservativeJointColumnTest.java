package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.geology.*;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual selected history -> stock-conservative geometry/source/rock cells. */
public final class CausalConservativeJointColumnTest {
    private static final long WORK=16_000_000;
    private static long checks;
    private static volatile String consumed;
    private static final List<NaturalJointGeologicalSupport.Tile> TILES=List.of(new NaturalJointGeologicalSupport.Tile("whole",-3,-3,2,2));
    private static final CausalJointCapabilityCompiler.IntactRockLimits ROCK=new CausalJointCapabilityCompiler.IntactRockLimits(10000,10000);
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "conservative-joint-column-prescribed-whole-history-lab-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Prescribed finite laboratory,not discovered natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(),"Prescribed whole-history primal boundary",true,0,false,false,0,0,0);
        }
    };
    private static CausalRockComponentCompiler.Manifest manifest() {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        return new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),
                m.maximumSegments(),m.particleLimits(),m.finalWater(),WORK);
    }
    private static CausalJointCapabilityCompiler.Declaration declaration(boolean water) {
        return new CausalJointCapabilityCompiler.Declaration(water?CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER:
                CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE));
    }
    private static CausalJointCapabilityCompiler.Limits compileLimits() {
        return new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),new SparseExactHydraulicTopology.Limits(4000,WORK),
                        new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,16,WORK))),
                new PlanningWorkGraph.Limits(20,20));
    }
    private static CausalConservativeJointColumnQuery.Limits queryLimits(long work) {
        return new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(64,4000,10000,10000,200000,
                CausalSpatialJointColumnQueryTest.POLICY,work),new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,work));
    }
    private static CausalConservativeJointColumnQuery.Outcome query(CausalJointCapabilityCompiler.Program p,List<Integer> ys,long work) {
        return p.conservativeJointCells(-34,-34,ys,queryLimits(work));
    }
    public static void main(String[] args) throws Exception {
        var m=manifest();var p=CausalJointCapabilityCompiler.compileWithIntactRock(m,TILES,LAB,declaration(true),compileLimits(),ROCK).requireComplete();
        if(args.length>0) {
            if(args.length!=2||!args[0].equals("profile"))throw new IllegalArgumentException("Expected profile and a new recording path");
            profile(p,java.nio.file.Path.of(args[1]));return;
        }
        var heights=new ArrayList<Integer>();heights.add(1100);for(int y=1568;y<1585;y++)heights.add(y);heights.add(1700);
        var out=query(p,heights,WORK);var batch=out.requireComplete();
        check(batch.programFingerprint().equals(p.fingerprint())&&batch.x()==-34&&batch.z()==-34,"bound to actual private graph owner and exact unit footprint");
        manual(p,heights,batch);scaledParity(p,heights);int positive=0,mixed=0,rock=0,air=0;
        for(var cell:batch.cells()) {
            var s=cell.phaseAndSources();
            check(s.sedimentSourcesIntegrated()&&s.sedimentSources().orElseThrow().bulkM3().equals(s.geometry().sedimentBulkM3()),"source bulk and phases use SAME conservative exact contacts");
            if(!s.geometry().sedimentBulkM3().isZero()) {
                positive++;check(s.sedimentSources().orElseThrow().sources().solidM3().upper()>0,"positive partial-height source remains visible");
                check(cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_GRAINS)
                        &&cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_NATIVE_SOURCE_ALLOCATION),"continuous source enclosures are not grain/native credits");
                check(!cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_PHASE_GEOMETRY_ALIGNMENT),"same exact contacts do not import historical projection mismatch");
            }
            if(cell.completePhase().isEmpty()) {
                mixed++;check(cell.intactRock().isEmpty()&&cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.MIXED_NATIVE_REPRESENTATION),"partial cube not replaced with centre material or whole-column density");
                if(!s.geometry().substrateBulkM3().isZero())check(cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.MIXED_ROCK_SOURCE),"mixed intact source remains unresolved");
            }
            if(cell.intactRock().isPresent()) {
                rock++;var actual=cell.intactRock().orElseThrow();var direct=p.requireIntactRock().cube(-34,cell.y(),-34,new CausalRockEvolutionCompiler.CubeLimits(4000,WORK)).requireComplete();
                check(actual.queryFingerprint().equals(direct.queryFingerprint())
                        &&actual.properties().referenceMaterial().equals(direct.properties().referenceMaterial())
                        &&actual.properties().normalEnvelope().equals(direct.properties().normalEnvelope())
                        &&actual.properties().historyFingerprint().equals(direct.properties().historyFingerprint())
                        &&actual.massKg()==direct.massKg()&&actual.solidCubicMetres()==direct.solidCubicMetres(),"whole-cube independent source query agrees with shared column");
                var oracle=m.geology().declaration().history().sample(-33.5,cell.y()+.5,-33.5);
                check(oracle.equals(actual.properties().referenceMaterial()),"actual original history,not generic rock");
            }
            if(cell.materialResolution()==CausalJointColumnQuery.MaterialResolution.AIR)air++;
            check(!cell.nativeSourceAllocationsKnown()&&!cell.intactSourceFabricInheritedBySediment()&&!cell.nativeBlockQuantizationPerformed()&&!cell.publicationAuthorized(),"no invented native/grain authority");
        }
        check(positive>0&&mixed>0&&rock>0&&air>0,"actual positive sources,mixed boundary,intact and air all exercised");
        check(batch.sameStockGeometryAndSourcesProved()&&!batch.globalStockSpent()&&!batch.spatialWaterSourcePartitionResolved()
                &&!batch.wholeHistoryRockMassClosureProved()&&!batch.nativeBlockQuantizationPerformed()&&!batch.naturalPhysicalClosureProved()&&!batch.publicationAuthorized(),"geometry join grants neither global mass nor publication");
        budgets(p,heights,out);selection(m,heights);cancellation(p,heights,batch.fingerprint());
        intactPortions(p,m,heights,batch);
        owner(batch,Collections.newSetFromMap(new IdentityHashMap<>()));
        try {batch.cells().clear();throw new AssertionError("mutable cells");}catch(UnsupportedOperationException expected){checks++;}
        var positiveHeights=batch.cells().stream().filter(cell->!cell.phaseAndSources().geometry().sedimentBulkM3().isZero()).map(CausalConservativeJointColumnQuery.Cell::y).toList();
        cost(p,List.of(1100,positiveHeights.getFirst(),positiveHeights.getLast(),1700));
        System.out.println("CAUSAL_CONSERVATIVE_JOINT_COLUMN_OK checks="+checks+" positive_cells="+positive+" mixed_cells="+mixed
                +" intact_cells="+rock+" air_cells="+air+" actual_three_epoch_history=true shared_conservative_source_phase_geometry=true"
                +" mixed_intact_source=false native=false global_debits=false natural_closure=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void manual(CausalJointCapabilityCompiler.Program p,List<Integer> heights,CausalConservativeJointColumnQuery.Batch actual) throws Exception {
        var c=queryLimits(WORK).cells();
        var footprint=p.surface().prepareDemandSourceFootprint(-34,-34,-33,-33,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),c.policy()).requireComplete();
        var bound=p.requireWater().bindFootprint(footprint,queryLimits(WORK).water()).requireComplete();
        var slabs=heights.stream().map(y->new SparseConservativeSedimentStratigraphy.Slab(y,y+1d)).toList();
        var expected=bound.measureSedimentSourcesScaledSharedMoments(slabs,64,WORK).requireComplete();
        check(actual.phases().equals(expected),"independent manual lower pipeline reproduces complete source records,pool correlations and exact phase geometry");
        demandSourceParity(p,heights);
        var direct=p.surface().slice(-34,-34,-33,-33,1571,1572,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),c.policy()).requireComplete();
        var compiled=actual.cells().stream().filter(cell->cell.y()==1571).findFirst().orElseThrow().phaseAndSources().sedimentSources().orElseThrow();
        check(direct.bulkM3().equals(compiled.bulkM3()),"independent unprepared slice retains exact clipped source bulk");
        check(direct.sources().solidM3().lower()<=compiled.sources().solidM3().upper()&&compiled.sources().solidM3().lower()<=direct.sources().solidM3().upper(),"independent source solid enclosures overlap");
        check(direct.sources().massKg().lower()<=compiled.sources().massKg().upper()&&compiled.sources().massKg().lower()<=direct.sources().massKg().upper(),"independent source mass enclosures overlap");
    }
    private static void demandSourceParity(CausalJointCapabilityCompiler.Program p,List<Integer> heights) throws Exception {
        var limits=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);var policy=queryLimits(WORK).cells().policy();
        for(int[] xz:new int[][]{{-34,-34},{-35,-34},{-34,-35}}) {
            var eager=p.surface().prepareFootprint(xz[0],xz[1],xz[0]+1d,xz[1]+1d,limits,policy);
            var demand=p.surface().prepareDemandSourceFootprint(xz[0],xz[1],xz[0]+1d,xz[1]+1d,limits,policy);
            var old=eager.requireComplete();var now=demand.requireComplete();
            check(old.executor().equals(SparseConservativeSedimentStratigraphy.FOOTPRINT)
                    &&now.executor().equals(SparseConservativeSedimentStratigraphy.DEMAND_FOOTPRINT)&&!old.fingerprint().equals(now.fingerprint()),"distinct admitted execution provenance,old footprint route preserved");
            check(demand.workConsumed()<eager.workConsumed(),"fixed-policy source preparation deferred,not free or cached");
            var slabs=heights.stream().map(y->new SparseConservativeSedimentStratigraphy.Slab(y,y+1d)).toList();
            for(int mode=0;mode<3;mode++) {
                var reference=mode==0?old.measureSlabs(slabs,64,WORK):mode==1?old.measureSlabsBoundedMoments(slabs,64,WORK):old.measureSlabsSharedMoments(slabs,64,WORK);
                var candidate=mode==0?now.measureSlabs(slabs,64,WORK):mode==1?now.measureSlabsBoundedMoments(slabs,64,WORK):now.measureSlabsSharedMoments(slabs,64,WORK);
                check(reference.reason().equals(candidate.reason())&&reference.slices().isPresent()==candidate.slices().isPresent(),"all three numerical observers retain completion or explicit refusal");
                if(reference.slices().isPresent())jointFacts(reference.requireComplete(),candidate.requireComplete());
            }
            var complete=now.measureSlabsSharedMoments(slabs,64,WORK);complete.requireComplete();
            jointFacts(complete.requireComplete(),now.measureSlabsSharedMoments(slabs,64,complete.workConsumed()).requireComplete());
            check(now.measureSlabsSharedMoments(slabs,64,complete.workConsumed()-1).slices().isEmpty(),"deferred coefficient compilation and final output share exact/one-short allowance");
            jointFacts(complete.requireComplete().reversed(),now.measureSlabsSharedMoments(slabs.reversed(),64,WORK).requireComplete());
            var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->now.measureSlabsSharedMoments(slabs,64,WORK));
            var calls=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(
                    ()->calls.incrementAndGet()>=Math.max(1,sites.get()/2),()->now.measureSlabsSharedMoments(slabs,64,WORK)));
            jointFacts(complete.requireComplete(),now.measureSlabsSharedMoments(slabs,64,WORK).requireComplete());
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(3)) {
                var jobs=new ArrayList<java.util.concurrent.Callable<List<SparseConservativeSedimentStratigraphy.JointSlice>>>();
                for(int i=0;i<6;i++)jobs.add(()->now.measureSlabsSharedMoments(slabs,64,WORK).requireComplete());
                for(var result:pool.invokeAll(jobs))jointFacts(complete.requireComplete(),result.get());
            }
            var emptySlabs=List.of(new SparseConservativeSedimentStratigraphy.Slab(1100,1101),new SparseConservativeSedimentStratigraphy.Slab(1700,1701));
            var emptyOld=old.measureSlabsSharedMoments(emptySlabs,64,WORK);var emptyNow=now.measureSlabsSharedMoments(emptySlabs,64,WORK);
            jointFacts(emptyOld.requireComplete(),emptyNow.requireComplete());
            check(demand.workConsumed()+emptyNow.workConsumed()<eager.workConsumed()+emptyOld.workConsumed(),"proved empty demands do not prepare unrelated moment coefficients");
        }
        demandCost(p,List.of(1100,1568,1569,1700));
        demandCost(p,List.of(1100,1700));
    }
    private static void jointFacts(List<SparseConservativeSedimentStratigraphy.JointSlice> a,List<SparseConservativeSedimentStratigraphy.JointSlice> b) {
        check(a.size()==b.size(),"complete slice count,not sampled equality");
        for(int i=0;i<a.size();i++) {
            var x=a.get(i);var y=b.get(i);
            check(x.slab().equals(y.slab())&&x.sediment().equals(y.sediment())&&x.substrateBulkM3().equals(y.substrateBulkM3())
                    &&x.unclassifiedOpenM3().equals(y.unclassifiedOpenM3())&&x.totalM3().equals(y.totalM3()),"all exact source identities,solid/mass endpoints,geometry and receipt metadata equal;only admitted footprint provenance differs");
        }
    }
    private record SourcePipeline(SparseConservativeBasinPhaseFootprint.Batch batch,long work) { }
    private static SourcePipeline sourcePipeline(CausalJointCapabilityCompiler.Program p,List<Integer> heights,boolean demand) {
        return sourcePipeline(p,heights,demand,false);
    }
    private static SourcePipeline sourcePipeline(CausalJointCapabilityCompiler.Program p,List<Integer> heights,boolean demand,boolean scaled) {
        var limits=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);var policy=queryLimits(WORK).cells().policy();
        var f=demand?p.surface().prepareDemandSourceFootprint(-34,-34,-33,-33,limits,policy):p.surface().prepareFootprint(-34,-34,-33,-33,limits,policy);
        long work=f.workConsumed();var water=p.requireWater().bindFootprint(f.requireComplete(),new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK-work));
        work+=water.workConsumed();var slabs=heights.stream().map(y->new SparseConservativeSedimentStratigraphy.Slab(y,y+1d)).toList();
        var bound=water.requireComplete();
        var result=scaled?bound.measureSedimentSourcesScaledSharedMoments(slabs,64,WORK-work):bound.measureSedimentSourcesSharedMoments(slabs,64,WORK-work);work+=result.workConsumed();
        return new SourcePipeline(result.requireComplete(),work);
    }
    private static void phaseFacts(SparseConservativeBasinPhaseFootprint.Batch a,SparseConservativeBasinPhaseFootprint.Batch b) {
        phaseFacts(a,b,false);
    }
    private static void phaseFacts(SparseConservativeBasinPhaseFootprint.Batch a,SparseConservativeBasinPhaseFootprint.Batch b,boolean scaled) {
        check(a.allocationFingerprint().equals(b.allocationFingerprint())&&a.headVectorCorrelationFingerprint().equals(b.headVectorCorrelationFingerprint())
                &&a.originalDomainWaterM3().equals(b.originalDomainWaterM3())&&a.observedPools().equals(b.observedPools())&&a.slices().size()==b.slices().size(),"same finite allocation,heads and original stock");
        for(int i=0;i<a.slices().size();i++) {
            var x=a.slices().get(i);var y=b.slices().get(i);var g=x.geometry();var h=y.geometry();
            if(scaled)sourceFacts(x.sedimentSources().orElseThrow(),y.sedimentSources().orElseThrow());
            check(x.open().equals(y.open())&&x.waterByPool().equals(y.waterByPool())&&(scaled||x.sedimentSources().equals(y.sedimentSources()))
                    &&g.slab().equals(h.slab())&&g.queryModel().equals(h.queryModel())&&g.substrateBulkM3().equals(h.substrateBulkM3())
                    &&g.sedimentBulkM3().equals(h.sedimentBulkM3())&&g.unclassifiedOpenM3().equals(h.unclassifiedOpenM3())&&g.totalM3().equals(h.totalM3()),"every source and coupled per-pool phase field equal,only execution provenance differs");
        }
    }
    private static void sourceFacts(SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice a,SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice b) {
        var x=a.sources();var y=b.sources();
        check(x.queryModel().equals(SparseConservativeSedimentStratigraphy.SHARED_MARGINAL_QUERY)
                &&y.queryModel().equals(SparseConservativeSedimentStratigraphy.SCALED_SHARED_QUERY)
                &&!x.observerFingerprint().equals(y.observerFingerprint()),"explicit numerical admission provenance,not a saved physical model change");
        var normalized=new SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice(x.programFingerprint(),y.queryModel(),y.observerFingerprint(),x.policy(),
                x.minX(),x.minZ(),x.maxX(),x.maxZ(),x.minY(),x.maxY(),x.areaM2(),x.bulkM3(),x.solidM3(),x.massKg(),x.layers());
        check(normalized.equals(y)&&a.bulkM3().equals(b.bulkM3())&&a.layers().equals(b.layers()),"every physical receipt field equal,including all source identities and endpoint bits");
    }
    private static void scaledParity(CausalJointCapabilityCompiler.Program p,List<Integer> heights) throws Exception {
        var policy=queryLimits(WORK).cells().policy();
        for(int[] xz:new int[][]{{-34,-34},{-35,-34},{-34,-35}}) {
            var footprint=p.surface().prepareDemandSourceFootprint(xz[0],xz[1],xz[0]+1d,xz[1]+1d,
                    new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),policy).requireComplete();
            var bound=p.requireWater().bindFootprint(footprint,queryLimits(WORK).water()).requireComplete();
            for(var ys:List.of(heights,heights.reversed(),List.of(1569,1568,1569,1100),List.of(1100,1700))) {
                var slabs=ys.stream().map(y->new SparseConservativeSedimentStratigraphy.Slab(y,y+1d)).toList();
                var reference=bound.measureSedimentSourcesSharedMoments(slabs,64,WORK).requireComplete();
                var candidate=bound.measureSedimentSourcesScaledSharedMoments(slabs,64,WORK);
                phaseFacts(reference,candidate.requireComplete(),true);
                check(!reference.observerFingerprint().equals(candidate.requireComplete().observerFingerprint()),"bound batch binds selected numerical executor");
                check(bound.measureSedimentSourcesScaledSharedMoments(slabs,64,candidate.workConsumed()-1).batch().isEmpty(),"new series work and water/source join share one-short limit");
                check(bound.measureSedimentSourcesScaledSharedMoments(slabs,64,candidate.workConsumed()).requireComplete().equals(candidate.requireComplete()),"new executor exact work limit completes entire atomic batch");
            }
            var slabs=List.of(new SparseConservativeSedimentStratigraphy.Slab(1568,1569),new SparseConservativeSedimentStratigraphy.Slab(1569,1570));
            var expected=bound.measureSedimentSourcesScaledSharedMoments(slabs,64,WORK).requireComplete();
            var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->bound.measureSedimentSourcesScaledSharedMoments(slabs,64,WORK));
            var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(
                    ()->seen.incrementAndGet()>sites.get()/2,()->bound.measureSedimentSourcesScaledSharedMoments(slabs,64,WORK)));
            check(bound.measureSedimentSourcesScaledSharedMoments(slabs,64,WORK).requireComplete().equals(expected),"cancelled candidate retains no coefficient scratch");
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var jobs=List.<java.util.concurrent.Callable<SparseConservativeBasinPhaseFootprint.Batch>>of(
                        ()->bound.measureSedimentSourcesScaledSharedMoments(slabs,64,WORK).requireComplete(),
                        ()->bound.measureSedimentSourcesScaledSharedMoments(slabs,64,WORK).requireComplete());
                for(var result:pool.invokeAll(jobs))check(result.get().equals(expected),"same immutable bound reusable across parallel scaled series invocations");
            }
        }
        scaledCost(p,List.of(1100,1568,1569,1700));scaledCost(p,List.of(1100,1700));
        for(var ys:List.of(heights,heights.reversed(),List.of(1569,1568,1569,1100))) {
            var old=CausalConservativeJointColumnQuery.queryReference(p,-34,-34,ys,queryLimits(WORK)).requireComplete();
            completeFacts(old,query(p,ys,WORK).requireComplete());
        }
        completeCost(p,List.of(1100,1568,1569,1700));
    }
    private static void completeFacts(CausalConservativeJointColumnQuery.Batch a,CausalConservativeJointColumnQuery.Batch b) {
        check(a.programFingerprint().equals(b.programFingerprint())&&a.x()==b.x()&&a.z()==b.z()&&a.cells().size()==b.cells().size()
                &&!a.fingerprint().equals(b.fingerprint()),"same immutable physical program and coordinates,distinct admitted query executor");
        phaseFacts(a.phases(),b.phases(),true);
        for(int i=0;i<a.cells().size();i++) {
            var x=a.cells().get(i);var y=b.cells().get(i);
            check(x.y()==y.y()&&x.completePhase().equals(y.completePhase())&&x.materialResolution()==y.materialResolution()
                    &&x.unresolvedObligations().equals(y.unresolvedObligations())&&x.intactRockReason().equals(y.intactRockReason())
                    &&x.intactRock().isPresent()==y.intactRock().isPresent(),"all actual rock/source resolution and unresolved obligations retained");
            if(x.intactRock().isPresent()) {
                var r=x.intactRock().orElseThrow();var s=y.intactRock().orElseThrow();var rp=r.properties();var sp=s.properties();
                check(r.finalGeometryFingerprint().equals(s.finalGeometryFingerprint())&&r.queryFingerprint().equals(s.queryFingerprint())
                        &&rp.x()==sp.x()&&rp.y()==sp.y()&&rp.z()==sp.z()&&rp.programFingerprint().equals(sp.programFingerprint())
                        &&rp.historyFingerprint().equals(sp.historyFingerprint())&&rp.referenceMaterial().equals(sp.referenceMaterial())
                        &&rp.normalEnvelope().equals(sp.normalEnvelope())&&r.massKg()==s.massKg()&&r.solidCubicMetres()==s.solidCubicMetres(),
                        "every privately constructed intact source field equal,not object identity or hash alone");
            }
        }
    }
    private static void completeCost(CausalJointCapabilityCompiler.Program p,List<Integer> heights) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long id=Thread.currentThread().threadId();
        long[] r=new long[8],c=new long[8],rb=new long[8],cb=new long[8];long oldWork=0,newWork=0;
        for(int i=-4;i<8;i++) {
            CausalConservativeJointColumnQuery.Outcome old=null,now=null;
            for(int pass=0;pass<2;pass++) {
                boolean scaled=((i&1)==0)==(pass==0);long bytes=bean.getThreadAllocatedBytes(id),time=System.nanoTime();
                var value=scaled?query(p,heights,WORK):CausalConservativeJointColumnQuery.queryReference(p,-34,-34,heights,queryLimits(WORK));
                consumed=value.requireComplete().fingerprint();long ns=System.nanoTime()-time,allocated=bean.getThreadAllocatedBytes(id)-bytes;
                if(scaled){now=value;if(i>=0){c[i]=ns;cb[i]=allocated;}}else{old=value;if(i>=0){r[i]=ns;rb[i]=allocated;}}
            }
            completeFacts(old.requireComplete(),now.requireComplete());oldWork=old.workConsumed();newWork=now.workConsumed();
        }
        System.out.println("SCALED_COMPLETE_JOINT_PAIRED_COST reference_ns="+Arrays.toString(r)+" candidate_ns="+Arrays.toString(c)
                +" reference_thread_bytes="+Arrays.toString(rb)+" candidate_thread_bytes="+Arrays.toString(cb)+" reference_work="+oldWork+" candidate_work="+newWork
                +" heights="+heights+" warmup_pairs=4 measured_pairs=8 alternating=true same_exact_physical_records=true changed_numerical_admission=true"
                +" includes_footprint_compile_bind_integrate_rock=true upstream_history=false native=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void scaledCost(CausalJointCapabilityCompiler.Program p,List<Integer> heights) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long id=Thread.currentThread().threadId();
        long[] r=new long[8],c=new long[8],rb=new long[8],cb=new long[8];long oldWork=0,newWork=0;
        for(int i=-4;i<8;i++) {
            SourcePipeline old=null,now=null;
            for(int pass=0;pass<2;pass++) {
                boolean scaled=((i&1)==0)==(pass==0);long bytes=bean.getThreadAllocatedBytes(id),time=System.nanoTime();
                var value=sourcePipeline(p,heights,true,scaled);consumed=value.batch().observerFingerprint();
                long ns=System.nanoTime()-time,allocated=bean.getThreadAllocatedBytes(id)-bytes;
                if(scaled){now=value;if(i>=0){c[i]=ns;cb[i]=allocated;}}else{old=value;if(i>=0){r[i]=ns;rb[i]=allocated;}}
            }
            phaseFacts(old.batch(),now.batch(),true);oldWork=old.work();newWork=now.work();
        }
        System.out.println("SCALED_SOURCE_PIPELINE_PAIRED_COST reference_ns="+Arrays.toString(r)+" candidate_ns="+Arrays.toString(c)
                +" reference_thread_bytes="+Arrays.toString(rb)+" candidate_thread_bytes="+Arrays.toString(cb)+" reference_work="+oldWork+" candidate_work="+newWork
                +" heights="+heights+" warmup_pairs=4 measured_pairs=8 alternating=true same_exact_physical_records=true changed_numerical_admission=true"
                +" includes_footprint_compile_bind_integrate=true upstream_history=false intact_query=false native=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void demandCost(CausalJointCapabilityCompiler.Program p,List<Integer> heights) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long id=Thread.currentThread().threadId();
        long[] r=new long[8],c=new long[8],rb=new long[8],cb=new long[8];long oldWork=0,newWork=0;
        for(int i=-4;i<8;i++) {
            SourcePipeline old=null,now=null;
            for(int pass=0;pass<2;pass++) {
                boolean demand=((i&1)==0)==(pass==0);long bytes=bean.getThreadAllocatedBytes(id),time=System.nanoTime();
                var value=sourcePipeline(p,heights,demand);consumed=value.batch().observerFingerprint();
                long ns=System.nanoTime()-time,allocated=bean.getThreadAllocatedBytes(id)-bytes;
                if(demand){now=value;if(i>=0){c[i]=ns;cb[i]=allocated;}}else{old=value;if(i>=0){r[i]=ns;rb[i]=allocated;}}
            }
            phaseFacts(old.batch(),now.batch());oldWork=old.work();newWork=now.work();
        }
        check(newWork<=oldWork,"demand preparation cannot charge more coefficient work;full deposition coverage may require every group");
        System.out.println("DEMAND_SOURCE_PIPELINE_PAIRED_COST reference_ns="+Arrays.toString(r)+" candidate_ns="+Arrays.toString(c)
                +" reference_thread_bytes="+Arrays.toString(rb)+" candidate_thread_bytes="+Arrays.toString(cb)+" reference_work="+oldWork+" candidate_work="+newWork
                +" heights="+heights+" warmup_pairs=4 measured_pairs=8 alternating=true same_exact_physical_records=true changed_execution_provenance=true"
                +" includes_footprint_compile_bind_integrate=true upstream_history=false intact_query=false native=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void budgets(CausalJointCapabilityCompiler.Program p,List<Integer> heights,CausalConservativeJointColumnQuery.Outcome observed) {
        for(long work:new long[]{1,2,100,observed.workConsumed()-1,observed.workConsumed()}) {
            var out=query(p,heights,work);check(out.workConsumed()<=work&&out.batch().isPresent()==(work==observed.workConsumed()),"one shared allowance/exact and one-short including final owner: "+out.reason());
        }
        var tooMany=new AbstractList<Integer>() {public int size(){return 65;}public Integer get(int i){throw new AssertionError("read before size admission");}};
        check(query(p,tooMany,WORK).reason().equals("CELL_LIMIT"),"oversized input refused without element access");
        check(query(p,List.of(),WORK).reason().equals("CELL_LIMIT"),"empty batch refused");
        check(query(p,List.of(1100,1100),WORK).requireComplete().cells().size()==2,"duplicates preserve caller order without source stock debit");
        check(query(p,List.of(1700,1100,1571,1100),WORK).requireComplete().cells().stream().map(CausalConservativeJointColumnQuery.Cell::y).toList()
                .equals(List.of(1700,1100,1571,1100)),"nonmonotonic and repeated requests preserve their identity and order");
        var deep=query(p,List.of(999),WORK).requireComplete().cells().getFirst();
        check(deep.completePhase().orElseThrow()==SparseFinalPhaseColumnPlan.Phase.ROCK&&deep.intactRock().isEmpty()
                &&deep.intactRockReason().equals("UNSOURCED_DEPTH")
                &&deep.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.INTACT_ROCK_UNRESOLVED),"geometric substrate below supplied history is not generic rock");
        rejects(IllegalArgumentException.class,()->query(p,List.of(TallWorldSpec.MIN_Y-1),WORK));
        rejects(IllegalArgumentException.class,()->query(p,List.of(TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT),WORK));
        rejects(IllegalArgumentException.class,()->p.conservativeJointCells(30_000_000,-34,heights,queryLimits(WORK)));
        var tinyWater=new CausalConservativeJointColumnQuery.Limits(queryLimits(WORK).cells(),new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,1));
        check(p.conservativeJointCells(-34,-34,heights,tinyWater).batch().isEmpty(),"independent water binding stage allowance enforced inside total");
        var c=queryLimits(WORK).cells();var tinySources=new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(64,4000,1,10000,200000,c.policy(),WORK),queryLimits(WORK).water());
        int maximum=p.conservativeJointCells(-34,-34,heights,queryLimits(WORK)).requireComplete().cells().stream().mapToInt(cell->cell.phaseAndSources().sedimentSources().orElseThrow().sources().layers().stream().mapToInt(l->l.sources().size()).sum()).max().orElseThrow();
        check(maximum>1&&p.conservativeJointCells(-34,-34,heights,tinySources).reason().equals("SOURCE_COMPONENT_LIMIT"),"real component cap refuses whole batch,not partial outputs");
        var tinyFootprint=new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(64,1,10000,10000,200000,c.policy(),WORK),queryLimits(WORK).water());
        check(p.conservativeJointCells(-34,-34,heights,tinyFootprint).reason().equals("FOOTPRINT_STRUCTURE_LIMIT"),"candidate cap applied during original triangle discovery");
        var tinyFaces=new CausalConservativeJointColumnQuery.Limits(c,new SparseConservativeBasinPhaseFootprint.Limits(4000,1,4000,WORK));
        check(p.conservativeJointCells(-34,-34,heights,tinyFaces).reason().equals("WATER_BIND_STRUCTURE_LIMIT"),"actual hydraulic face cap withholds batch");
        check(p.conservativeJointCells(-1000,-1000,List.of(1100),queryLimits(WORK)).batch().isEmpty(),"outside solved support is not air");
    }
    private static void selection(CausalRockComponentCompiler.Manifest m,List<Integer> heights) {
        var old=CausalJointCapabilityCompiler.compile(m,TILES,LAB,declaration(true),compileLimits()).requireComplete();
        check(query(old,heights,WORK).reason().equals("INTACT_ROCK_CAPABILITY_UNAVAILABLE"),"unselected source never silently prepared");
        var dry=CausalJointCapabilityCompiler.compileWithIntactRock(m,TILES,LAB,declaration(false),compileLimits(),ROCK).requireComplete();
        check(query(dry,heights,WORK).reason().equals("WATER_CAPABILITY_UNAVAILABLE"),"unselected final water is not proof of air or dryness");
    }
    private static void cancellation(CausalJointCapabilityCompiler.Program p,List<Integer> heights,String fingerprint) throws Exception {
        var checkpoints=new AtomicInteger();PlanningCancellation.run(()->{checkpoints.incrementAndGet();return false;},()->query(p,heights,WORK).requireComplete());
        for(int cutoff:new int[]{1,checkpoints.get()/2,checkpoints.get()-5}) {
            var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>cutoff,()->query(p,heights,WORK)));
        }
        check(query(p,heights,WORK).requireComplete().fingerprint().equals(fingerprint),"cancelled query leaves immutable program reusable");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var f:pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(()->query(p,heights,WORK).requireComplete().fingerprint(),()->query(p,heights,WORK).requireComplete().fingerprint())))
                check(f.get().equals(fingerprint),"concurrent invocation-local source arithmetic deterministic");
        }
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        check(!(value instanceof CausalJointCapabilityCompiler.Program)&&!(value instanceof SparseConservativeSedimentStratigraphy.Program)
                &&!(value instanceof GeologicalHistory)&&!(value instanceof SparseLandscapeEvolution.Result)&&!(value instanceof SparseLandscapeEvolution.Mesh)
                &&!(value instanceof SparseExactBasinStorage.Program)&&!(value instanceof NaturalJointGeologicalSupport.Executed)
                &&!(value instanceof SparseConservativeSedimentStratigraphy.Footprint),"returned batch retains no parent program,footprint or solver scratch");
        if(value instanceof Map<?,?> map){for(var e:map.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(value instanceof Iterable<?> list){for(var item:list)owner(item,seen);return;}
        if(value instanceof Optional<?> o){if(o.isPresent())owner(o.orElseThrow(),seen);return;}
        var type=value.getClass();if(type.isEnum()||!type.getName().startsWith("com.geolab."))return;
        for(var f:type.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){f.setAccessible(true);owner(f.get(value),seen);}
    }
    private static void intactPortions(CausalJointCapabilityCompiler.Program p,CausalRockComponentCompiler.Manifest manifest,
                                       List<Integer> heights,CausalConservativeJointColumnQuery.Batch original) throws Exception {
        var result=p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(WORK));var b=result.requireComplete();
        check(!b.fingerprint().equals(original.fingerprint())&&b.phases().equals(original.phases()),"explicit cut-source observer does not change any water,sediment or contact receipt");
        int partial=0,whole=0;
        for(int i=0;i<b.cells().size();i++) {
            var c=b.cells().get(i);var old=original.cells().get(i);var bulk=c.phaseAndSources().geometry().substrateBulkM3();
            check(c.y()==old.y()&&c.completePhase().equals(old.completePhase())&&c.materialResolution()==old.materialResolution(),"new source receipt does not quantize or replace mixed native phases");
            if(bulk.isZero()) {check(c.intactPortion().isEmpty(),"empty substrate has no material credit");continue;}
            var v=c.intactPortion().orElseThrow();var properties=v.sourceProperties();var measure=v.measure();
            check(v.programFingerprint().equals(p.fingerprint())&&v.footprintFingerprint().equals(c.phaseAndSources().geometry().footprintFingerprint())
                    &&v.rockQueryFingerprint().equals(p.requireIntactRock().fingerprint())
                    &&properties.historyFingerprint().equals(manifest.geology().declaration().history().fingerprint())
                    &&properties.x()==-34&&properties.y()==c.y()&&properties.z()==-34,"exact cut receipt bound to private source owner,full history,footprint and cube");
            check(v.localSubstrateSourceResolved()&&!v.continuousOrientationConstant()&&!v.wholeHistoryRockMassClosureProved()
                    &&!v.globalStockSpent()&&!v.nativeBlockQuantizationPerformed()&&!v.publicationAuthorized(),"local source proof has no native/global/constant-fabric authority");
            exactRockMeasure(properties,measure);check(measure.bulkM3().equals(bulk),"cut uses actual exact substrate volume,not whole-cube nominal properties");
            for(double dz:new double[]{0,.25,.5,.75,1})for(double dy:new double[]{0,.25,.5,.75,1})for(double dx:new double[]{0,.25,.5,.75,1}) {
                var expected=manifest.geology().declaration().history().sample(-34+dx,c.y()+dy,-34+dz);var actual=properties.referenceMaterial();
                check(expected.unitId().equals(actual.unitId())&&expected.lithology()==actual.lithology()&&expected.origin().equals(actual.origin())
                        &&expected.properties().equals(actual.properties())&&expected.alteration().equals(actual.alteration()),"independent dense full-history oracle covers entire certified cube,not just its substrate centre");
            }
            if(c.completePhase().isEmpty()) {
                partial++;check(c.intactRock().isEmpty()&&!c.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.MIXED_ROCK_SOURCE)
                        &&c.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.MIXED_NATIVE_REPRESENTATION),"only resolved source obligation removed;cut cell still needs native quantization");
            }else whole++;
            if(!c.phaseAndSources().geometry().sedimentBulkM3().isZero())check(c.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_NATIVE_SOURCE_ALLOCATION)
                    &&c.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_GRAINS),"intact proof cannot pay for sediment or inherit fabric into grains");
        }
        check(partial>0&&whole>0,"actual multiepoch history exercises positive cut substrate AND complete rock");
        int componentControls=0;
        for(var cell:b.cells())if(cell.completePhase().isEmpty()&&cell.intactPortion().isPresent()) {
            int sediment=cell.phaseAndSources().sedimentSources().orElseThrow().sources().layers().stream().mapToInt(l->l.sources().size()).sum();
            if(sediment==0)continue;
            var base=queryLimits(WORK);var c=base.cells();
            var limited=new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(c.maximumCells(),c.maximumCandidatesPerStage(),sediment,
                    c.maximumLayers(),c.maximumEntries(),c.policy(),WORK),base.water());
            check(p.conservativeJointCells(-34,-34,List.of(cell.y()),limited).batch().isPresent(),"old source cap admits exactly the existing sediment components");
            check(p.conservativeJointCellsWithIntactPortions(-34,-34,List.of(cell.y()),limited).reason().equals("SOURCE_COMPONENT_LIMIT"),"new intact component debited in SAME per-cell source cap,not a free extra allocation");
            componentControls++;
        }
        check(componentControls>0,"positive mixed-source component-cap counterexample exercised");
        var exact=p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(result.workConsumed()));
        check(portionSnapshot(exact.requireComplete()).equals(portionSnapshot(b)),"all cut-source work and result ownership admitted at exact allowance");
        for(long cap:new long[]{1,2,result.workConsumed()/2,result.workConsumed()-1}) {
            var shortResult=p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(cap));
            check(shortResult.batch().isEmpty()&&shortResult.workConsumed()<=cap,"late source/measure budget failure withholds entire batch");
        }
        var reversed=p.conservativeJointCellsWithIntactPortions(-34,-34,heights.reversed(),queryLimits(WORK)).requireComplete();
        check(reversed.cells().size()==b.cells().size(),"reversed demand complete");
        for(int i=0;i<b.cells().size();i++)check(portionCell(reversed.cells().get(i)).equals(portionCell(b.cells().get(b.cells().size()-1-i))),"source amounts independent of demand order");
        var duplicates=p.conservativeJointCellsWithIntactPortions(-34,-34,List.of(1568,1568),queryLimits(WORK)).requireComplete();
        check(portionCell(duplicates.cells().getFirst()).equals(portionCell(duplicates.cells().getLast())),"duplicate observations are repeatable,NOT two spendable stock accounts");
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(WORK)));
        for(int cutoff:new int[]{1,sites.get()/2,sites.get()-3}) {
            var calls=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->calls.incrementAndGet()>=cutoff,
                    ()->p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(WORK))));
        }
        check(portionSnapshot(p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(WORK)).requireComplete()).equals(portionSnapshot(b)),"cancelled source measures retain no scratch");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var jobs=List.<java.util.concurrent.Callable<String>>of(
                    ()->portionSnapshot(p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(WORK)).requireComplete()),
                    ()->portionSnapshot(p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(WORK)).requireComplete()));
            for(var f:pool.invokeAll(jobs))check(f.get().equals(portionSnapshot(b)),"concurrent source measures use independent allowances and scratch");
        }
        owner(b,Collections.newSetFromMap(new IdentityHashMap<>()));
        var properties=b.cells().stream().flatMap(c->c.intactPortion().stream()).findFirst().orElseThrow().sourceProperties();
        rockArithmetic(properties);
        boundaryPortions(manifest,p);
        portionCost(p,List.of(1100,1568,1569,1700));
        check(p.conservativeJointCells(-34,-34,heights,queryLimits(WORK)).requireComplete().fingerprint().equals(original.fingerprint()),"old v3 result identity and obligations unchanged after explicit new query");
        System.out.println("CONSERVATIVE_INTACT_PORTIONS_OK partial_cells="+partial+" whole_cells="+whole
                +" exact_binary_porosity_density=true dense_full_history_source_oracle=true old_v3_unchanged=true native=false global_debits=false natural_closure=false");
    }
    static String portionSnapshot(CausalConservativeJointColumnQuery.Batch b) {
        var text=new StringBuilder(b.fingerprint()).append(':').append(b.phases());
        for(var c:b.cells())text.append('\n').append(portionCell(c));return text.toString();
    }
    private static String portionCell(CausalConservativeJointColumnQuery.Cell c) {
        return c.y()+":"+c.completePhase()+":"+c.materialResolution()+":"+c.unresolvedObligations()+":"+c.intactRockReason()+":"
                +c.intactPortion().map(v->v.fingerprint()+":"+v.sourceProperties().referenceMaterial()+":"+v.sourceProperties().normalEnvelope()+":"+v.measure()).orElse("NONE");
    }
    private static void exactRockMeasure(GeologicalCubeMaterialQuery.Properties source,SparseHomogeneousRockMeasure.Measure measure) {
        var bulk=fraction(measure.bulkM3());var p=source.referenceMaterial().properties();
        var solid=bulk.multiply(Fraction.ONE.subtract(binary(p.porosity())));var pore=bulk.multiply(binary(p.porosity()));
        var mass=solid.multiply(binary(p.grainDensityKgM3()));
        check(fraction(measure.solidM3()).equals(solid)&&fraction(measure.poreM3()).equals(pore)&&fraction(measure.massKg()).equals(mass)
                &&solid.add(pore).equals(bulk),"independent BigDecimal/BigInteger rational oracle proves all exact constitutive quantities and closure");
        check(!measure.occupancyProved()&&!measure.globalStockSpent()&&!measure.nativeQuantizationPerformed()&&!measure.publicationAuthorized(),"standalone constitutive arithmetic is not source geometry authority");
    }
    private static void rockArithmetic(GeologicalCubeMaterialQuery.Properties properties) {
        var big=java.math.BigInteger.ONE;
        for(var bulk:List.of(new ExactRational(java.math.BigInteger.ZERO,big),new ExactRational(big,big),new ExactRational(big,java.math.BigInteger.valueOf(3)),
                new ExactRational(big,big.shiftLeft(1074)))) {
            var out=SparseHomogeneousRockMeasure.measure(properties,bulk,8192,WORK);exactRockMeasure(properties,out.requireComplete());
            check(SparseHomogeneousRockMeasure.measure(properties,bulk,8192,out.workConsumed()).requireComplete().equals(out.requireComplete()),"exact arithmetic allowance includes immutable result");
            check(SparseHomogeneousRockMeasure.measure(properties,bulk,8192,out.workConsumed()-1).measure().isEmpty(),"one-short arithmetic cannot leak partial exact mass");
        }
        check(SparseHomogeneousRockMeasure.measure(properties,new ExactRational(big,big.shiftLeft(1074)),64,WORK).reason().equals("RATIONAL_BITS_EXHAUSTED"),"subnormal subset not dropped on restricted rational budget");
        rejects(IllegalArgumentException.class,()->SparseHomogeneousRockMeasure.measure(properties,new ExactRational(big.negate(),big),8192,WORK));
        rejects(IllegalArgumentException.class,()->SparseHomogeneousRockMeasure.measure(properties,new ExactRational(java.math.BigInteger.TWO,big),8192,WORK));
    }
    private static void boundaryPortions(CausalRockComponentCompiler.Manifest manifest,CausalJointCapabilityCompiler.Program original) throws Exception {
        boundaryPortions(manifest,original,-34.875,-34.75,false,1);
        boundaryPortions(manifest,original,-34.25,-34.125,true,2);
    }
    private static void boundaryPortions(CausalRockComponentCompiler.Manifest manifest,CausalJointCapabilityCompiler.Program original,
                                         double bodyLow,double bodyHigh,boolean reachesDeclaredCut,int heterogeneousCells) throws Exception {
        check(original.surface().prepareDemandSourceFootprint(5,-34,6,-33,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),
                queryLimits(WORK).cells().policy()).reason().equals("SUPPORT_UNKNOWN"),"original solved support does not include dike;outside-support control preserved");
        // A sub-cell dike inside the already-closed laboratory. Neither a
        // viewport expansion nor a fictional water boundary supplies closure.
        var d=manifest.geology().declaration();var h=d.history();var old=h.intrusions().getFirst();var box=old.body();
        double historicTop=reachesDeclaredCut?h.paleoSurfaceY()-d.stripping().thicknessMetres():box.maxY();
        var thin=new GeologicalHistory.Box(bodyLow,bodyHigh,box.minY(),historicTop,box.minZ(),box.maxZ());
        var intrusion=new GeologicalHistory.Intrusion(old.id(),thin,old.supply(),
                new GeologicalHistory.Accommodation(-.0625,.0625,thin.volume()/2,thin.volume()/2,old.accommodation().mechanism()),
                old.cooling(),old.emplacementOrder(),old.coolingOrder(),old.rock());
        // Separate declared dry/flat control reaches the historic cut without
        // inventing an exterior receiver for rainfall on a flat open boundary.
        var history=new GeologicalHistory(h.parent(),h.layers(),List.of(intrusion),h.paleoSurfaceY(),
                reachesDeclaredCut?GeologicalFrame.unchanged():h.frame(),List.of(),List.of());
        var geology=CausalDryCompiler.compile(new CausalDryCompiler.Declaration(d.seed(),d.epoch(),history,d.historicalSupport(),d.outputDomain(),d.stripping(),d.requiredCapabilities()));
        var f=manifest.forcing();
        var forcing=reachesDeclaredCut?new CausalRockEvolutionCompiler.Forcing(0,f.runoffFraction(),f.sedimentPorosity(),f.parameters()):f;
        var hidden=new CausalRockComponentCompiler.Manifest(geology,manifest.epoch(),manifest.approvalEpoch(),manifest.minimumSourcedY(),forcing,manifest.evolution(),
                manifest.parentLimits(),manifest.maximumSegments(),manifest.particleLimits(),manifest.finalWater(),manifest.maximumCombinedWork());
        var p=CausalJointCapabilityCompiler.compileWithIntactRock(hidden,TILES,LAB,declaration(true),compileLimits(),ROCK).requireComplete();
        var footprint=p.surface().prepareDemandSourceFootprint(-35,-34,-34,-33,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),
                queryLimits(WORK).cells().policy()).requireComplete();
        var slabs=new ArrayList<SparseConservativeSedimentStratigraphy.Slab>();
        for(int y=1500;y<1650;y++)slabs.add(new SparseConservativeSedimentStratigraphy.Slab(y,y+1d));
        var contacts=footprint.measureContactSlabs(slabs,256,WORK).requireComplete();
        var one=new ExactRational(java.math.BigInteger.ONE,java.math.BigInteger.ONE);
        int cut=contacts.stream().filter(c->!c.substrateBulkM3().isZero()&&!c.substrateBulkM3().equals(one))
                .mapToInt(c->(int)c.slab().minY()).findFirst().orElseThrow();
        var batch=p.conservativeJointCellsWithIntactPortions(-35,-34,List.of(cut,1100,999),queryLimits(WORK)).requireComplete();
        var cell=batch.cells().getFirst();
        check(cell.completePhase().isEmpty()&&!cell.phaseAndSources().geometry().substrateBulkM3().isZero()
                &&cell.intactPortion().isEmpty()&&cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.MIXED_ROCK_SOURCE)
                &&cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.MIXED_NATIVE_REPRESENTATION)
                &&cell.intactRockReason().equals("CUT_SOURCE_SOURCE_BOUNDARY_UNRESOLVED"),"actual cut on dike boundary retains unresolved source;centre material cannot pay the cut volume");
        check(batch.cells().get(1).intactPortion().isEmpty()&&batch.cells().get(1).unresolvedObligations().contains(CausalJointColumnQuery.Obligation.INTACT_ROCK_UNRESOLVED),"whole rock crossing source boundary not promoted by subset route");
        check(batch.cells().get(2).intactPortion().isEmpty()&&batch.cells().get(2).intactRockReason().equals("CUT_SOURCE_SOURCE_UNKNOWN"),"unsourced depth cannot borrow enclosing history material");
        var centre=history.sample(-34.5,1100.5,-33.5);var inside=history.sample((bodyLow+bodyHigh)/2,1100.5,-33.5);
        check(centre.lithology()!=inside.lithology(),"sub-cell dike counterexample actually defeats centre-only source sampling");
        occupiedPartitions(p,original,history,List.of(cut,1100,999),batch,heterogeneousCells);
    }
    private static void occupiedPartitions(CausalJointCapabilityCompiler.Program p,CausalJointCapabilityCompiler.Program original,
                                           GeologicalHistory history,List<Integer> heights,CausalConservativeJointColumnQuery.Batch old,int expectedHeterogeneous) throws Exception {
        var refinement=new CausalConservativeJointColumnQuery.SourceRefinement(12,4096);
        var out=p.conservativeJointCellsWithPartitionedRock(-35,-34,heights,queryLimits(WORK),refinement);var batch=out.requireComplete();
        check(batch.phases().equals(old.phases())&&!batch.fingerprint().equals(old.fingerprint()),"new explicit source partition leaves ALL old phase/sediment/water facts intact");
        int partial=0,heterogeneous=0,compared=0;boolean unknown=false;
        for(int i=0;i<2;i++) {
            var cell=batch.cells().get(i);var carrier=cell.partitionedIntact().orElseThrow();var m=carrier.measure();
            check(carrier.programFingerprint().equals(p.fingerprint())&&carrier.rockQueryFingerprint().equals(p.requireIntactRock().fingerprint())
                    &&m.partition().historyFingerprint().equals(history.fingerprint())
                    &&m.footprintFingerprint().equals(cell.phaseAndSources().geometry().footprintFingerprint()),"current private owner binds history,stock geometry,source and request");
            check(m.substrateBulkM3().equals(cell.phaseAndSources().geometry().substrateBulkM3()),"independent whole-cell phase agrees with sum of all source intersections");
            var amounts=new ArrayList<ExactRational>();amounts.add(m.unresolvedOccupiedBulkM3());
            for(var part:m.portions()) {
                var box=part.source().properties().box();var props=part.source().properties().referenceMaterial().properties();
                amounts.add(part.measure().bulkM3());
                var independent=p.surface().prepareDemandSourceFootprint(box.minX(),box.minZ(),box.maxX(),box.maxZ(),
                        new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),queryLimits(WORK).cells().policy()).requireComplete();
                var clip=independent.measureContactSlabs(List.of(new SparseConservativeSedimentStratigraphy.Slab(box.minY(),box.maxY())),1,WORK).requireComplete().getFirst();
                check(clip.substrateBulkM3().equals(part.measure().bulkM3()),"independent original stock-footprint preparation agrees with reclip of every source leaf");compared++;
                var bulk=fraction(part.measure().bulkM3());var solid=bulk.multiply(Fraction.ONE.subtract(binary(props.porosity())));
                check(fraction(part.measure().solidM3()).equals(solid)&&fraction(part.measure().poreM3()).equals(bulk.multiply(binary(props.porosity())))
                        &&fraction(part.measure().massKg()).equals(solid.multiply(binary(props.grainDensityKgM3()))),"actual selected per-source density and porosity independently conserve mass");
                if(!part.measure().bulkM3().equals(part.source().bulkM3()))partial++;
            }
            check(ExactRational.sum(amounts,8192,8192,WORK).requireComplete().equals(m.substrateBulkM3()),"resolved plus positive unknown occupied source volumes close exactly");
            for(var part:m.unresolved()) {
                var box=part.source().box();
                var independent=p.surface().prepareDemandSourceFootprint(box.minX(),box.minZ(),box.maxX(),box.maxZ(),
                        new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),queryLimits(WORK).cells().policy()).requireComplete();
                check(independent.measureContactSlabs(List.of(new SparseConservativeSedimentStratigraphy.Slab(box.minY(),box.maxY())),1,WORK)
                        .requireComplete().getFirst().substrateBulkM3().equals(part.occupiedBulkM3()),"EVERY unresolved occupied leaf independently clipped; no lost source strip");
            }
            if(m.portions().stream().filter(v->!v.measure().bulkM3().isZero()).map(v->v.source().properties().referenceMaterial().origin()).distinct().count()>1)heterogeneous++;
            if(!m.unresolvedOccupiedBulkM3().isZero()) {
                unknown=true;check(!m.allOccupiedSourcesResolved()&&cell.intactRockReason().equals("OCCUPIED_SOURCE_BOUNDARY_UNRESOLVED"),"real thermal numerical strip remains unresolved");
            }
            check(cell.intactRock().isEmpty()&&cell.materialResolution()==CausalJointColumnQuery.MaterialResolution.UNRESOLVED
                    &&cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.MIXED_NATIVE_REPRESENTATION),"mixed-source receipt cannot be converted to a centre-material native block");
            if(!cell.phaseAndSources().geometry().sedimentBulkM3().isZero())check(cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_GRAINS)
                    &&cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_NATIVE_SOURCE_ALLOCATION),"sediment/grain obligations survive rock-source resolution");
            check(!carrier.globalStockSpent()&&!carrier.nativeBlockQuantizationPerformed()&&!carrier.publicationAuthorized()
                    &&!carrier.wholeHistoryRockMassClosureProved(),"no global/native/world closure from a local intersection");
        }
        check(partial>0&&heterogeneous==expectedHeterogeneous&&unknown&&compared>3,"actual selected history exercises declared occupied source coverage AND thermal remainder: partial="
                +partial+" heterogeneous="+heterogeneous+" unknown="+unknown+" compared="+compared+" body="+history.intrusions().getFirst().body()+" heights="+heights
                +" sources="+batch.cells().stream().flatMap(c->c.partitionedIntact().stream()).map(c->c.measure().portions().stream()
                    .filter(v->!v.measure().bulkM3().isZero()).map(v->v.source().properties().referenceMaterial().origin()+":"+v.measure().bulkM3()).toList()).toList());
        if(expectedHeterogeneous==1) {
            var cut=batch.cells().getFirst();var m=cut.partitionedIntact().orElseThrow().measure();
            var intrusion=history.intrusions().getFirst();var body=intrusion.body();
            var at=new GeologicalHistory.Point((body.minX()+body.maxX())/2,cut.y()+.5,-33.5);
            check(history.frame().atEpoch(at,intrusion.coolingOrder()).y()>=body.maxY()
                    &&!history.sample(at.x(),at.y(),at.z()).origin().equals(intrusion.rock().origin()),"independent inverse fold puts this surface query ABOVE the historic dike,not inside an eroded dike assumption");
            check(m.allOccupiedSourcesResolved()!=cut.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.MIXED_ROCK_SOURCE),
                    "a single resolved origin does NOT erase any still-occupied unresolved source strip");
        }
        check(batch.cells().get(2).partitionedIntact().isEmpty()&&batch.cells().get(2).intactRockReason().equals("PARTITION_UNSOURCED_DEPTH"),"no source credit below declared depth");
        int coarseIndex=expectedHeterogeneous==1?1:0;
        var shallow=p.conservativeJointCellsWithPartitionedRock(-35,-34,List.of(heights.get(coarseIndex)),queryLimits(WORK),
                new CausalConservativeJointColumnQuery.SourceRefinement(0,1)).requireComplete().cells().getFirst().partitionedIntact().orElseThrow().measure();
        check(shallow.resolved().massKg().isZero()&&shallow.unresolvedOccupiedBulkM3().equals(shallow.substrateBulkM3()),"insufficient refinement leaves whole actual substrate unknown,not uniformly distributed source mass");
        check(partitionedSnapshot(p.conservativeJointCellsWithPartitionedRock(-35,-34,heights,queryLimits(out.workConsumed()),refinement).requireComplete())
                .equals(partitionedSnapshot(batch)),"exact shared selected query allowance includes split,geometry,constituents and all result ownership");
        for(long cap:new long[]{1,out.workConsumed()/2,out.workConsumed()-1}) {
            var refused=p.conservativeJointCellsWithPartitionedRock(-35,-34,heights,queryLimits(cap),refinement);
            check(refused.batch().isEmpty()&&refused.workConsumed()<=cap,"late intersection failure withholds ENTIRE selected batch");
        }
        var reversed=p.conservativeJointCellsWithPartitionedRock(-35,-34,heights.reversed(),queryLimits(WORK),refinement).requireComplete();
        for(int i=0;i<heights.size();i++)check(partitionedCell(batch.cells().get(i)).equals(partitionedCell(reversed.cells().get(heights.size()-1-i))),"occupied source facts independent of demand order");
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},
                ()->p.conservativeJointCellsWithPartitionedRock(-35,-34,heights,queryLimits(WORK),refinement));
        for(int cutoff:new int[]{1,sites.get()/2,sites.get()-1}) {
            var calls=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->calls.incrementAndGet()>=cutoff,
                    ()->p.conservativeJointCellsWithPartitionedRock(-35,-34,heights,queryLimits(WORK),refinement)));
        }
        check(partitionedSnapshot(p.conservativeJointCellsWithPartitionedRock(-35,-34,heights,queryLimits(WORK),refinement).requireComplete())
                .equals(partitionedSnapshot(batch)),"cancelled selected partitions retain no scratch");
        owner(batch,Collections.newSetFromMap(new IdentityHashMap<>()));
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var result:pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(
                    ()->partitionedSnapshot(p.conservativeJointCellsWithPartitionedRock(-35,-34,heights,queryLimits(WORK),refinement).requireComplete()),
                    ()->partitionedSnapshot(p.conservativeJointCellsWithPartitionedRock(-35,-34,heights,queryLimits(WORK),refinement).requireComplete()))))
                check(result.get().equals(partitionedSnapshot(batch)),"concurrent selected joint intersections retain isolated allowances and immutable ownership");
        }
        if(expectedHeterogeneous==2) {
            var q=queryLimits(WORK);var c=q.cells();
            var limited=new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(c.maximumCells(),c.maximumCandidatesPerStage(),1,
                    c.maximumLayers(),c.maximumEntries(),c.policy(),WORK),q.water());
            check(p.conservativeJointCells(-35,-34,List.of(heights.getFirst()),limited).batch().isPresent(),"old zero-sediment query fits one source slot before explicit rock partition");
            check(p.conservativeJointCellsWithPartitionedRock(-35,-34,List.of(heights.getFirst()),limited,refinement).reason().equals("SOURCE_COMPONENT_LIMIT"),
                    "positive occupied source leaves share the real per-cell component cap; no unbudgeted extra source array");
        }
        var base=original.conservativeJointCellsWithIntactPortions(-34,-34,List.of(1100,1568,1700),queryLimits(WORK)).requireComplete();
        var homogeneous=original.conservativeJointCellsWithPartitionedRock(-34,-34,List.of(1100,1568,1700),queryLimits(WORK),refinement).requireComplete();
        for(int i=0;i<3;i++)if(base.cells().get(i).intactPortion().isPresent())check(homogeneous.cells().get(i).partitionedIntact().orElseThrow().measure().resolved()
                .equals(base.cells().get(i).intactPortion().orElseThrow().measure()),"homogeneous whole AND cut source results agree with independent old subset path");
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long id=Thread.currentThread().threadId();
        long[] ns=new long[8],bytes=new long[8];long work=0;
        for(int sample=-4;sample<8;sample++) {
            long startBytes=bean.getThreadAllocatedBytes(id),start=System.nanoTime();
            var value=p.conservativeJointCellsWithPartitionedRock(-35,-34,List.of(heights.getFirst()),queryLimits(WORK),refinement);
            long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(id)-startBytes;
            check(value.requireComplete().cells().getFirst().partitionedIntact().orElseThrow().measure().substrateBulkM3()
                    .equals(batch.cells().getFirst().phaseAndSources().geometry().substrateBulkM3()),"cost retains same actual partial substrate");
            work=value.workConsumed();if(sample>=0){ns[sample]=elapsed;bytes[sample]=allocated;}
        }
        System.out.println("OCCUPIED_SOURCE_QUERY_COST ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)+" work="+work
                +" cells=1 footprint_water_sediment_rock_intersections_included=true history_precompiled=true native_client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
        System.out.println("CAUSAL_OCCUPIED_ROCK_SOURCES_OK partial_portions="+partial+" heterogeneous_cells="+heterogeneous+" independent_source_clips="+compared
                +" thermal_unknown_retained=true current_selected_owner=true native=false global_debits=false world_dispatch=false");
    }
    private static String partitionedCell(CausalConservativeJointColumnQuery.Cell c){
        return c.y()+":"+c.intactRockReason()+":"+c.unresolvedObligations()+":"+c.partitionedIntact().map(v->v.fingerprint()+":"+v.measure().resolved()+":"+v.measure().unresolvedOccupiedBulkM3()).orElse("NONE");
    }
    private static String partitionedSnapshot(CausalConservativeJointColumnQuery.Batch b){return b.fingerprint()+":"+b.cells().stream().map(CausalConservativeJointColumnTest::partitionedCell).toList();}
    private static void portionCost(CausalJointCapabilityCompiler.Program p,List<Integer> heights) {
        var sample=p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(WORK)).requireComplete();
        check(sample.cells().stream().anyMatch(c->c.completePhase().isEmpty()&&c.intactPortion().isPresent()),"cost fixture includes actual partial intact material");
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long id=Thread.currentThread().threadId();
        long[] oldNs=new long[8],newNs=new long[8],oldBytes=new long[8],newBytes=new long[8];long oldWork=0,newWork=0;
        for(int pair=-4;pair<8;pair++)for(int order=0;order<2;order++) {
            boolean portions=((pair+4+order)&1)==1;long bytes=bean.getThreadAllocatedBytes(id),time=System.nanoTime();
            var out=portions?p.conservativeJointCellsWithIntactPortions(-34,-34,heights,queryLimits(WORK)):query(p,heights,WORK);
            consumed=out.requireComplete().fingerprint();long elapsed=System.nanoTime()-time,allocated=bean.getThreadAllocatedBytes(id)-bytes;
            if(portions)newWork=out.workConsumed();else oldWork=out.workConsumed();
            if(pair>=0){if(portions){newNs[pair]=elapsed;newBytes[pair]=allocated;}else{oldNs[pair]=elapsed;oldBytes[pair]=allocated;}}
        }
        System.out.println("INTACT_PORTION_QUERY_COST old_ns="+Arrays.toString(oldNs)+" portion_ns="+Arrays.toString(newNs)
                +" old_thread_bytes="+Arrays.toString(oldBytes)+" portion_thread_bytes="+Arrays.toString(newBytes)+" old_work="+oldWork+" portion_work="+newWork
                +" heights="+heights+" warmup_pairs=4 measured_pairs=8 alternating=true additional_cut_source_product=true NOT_speedup_comparison=true"
                +" upstream_history=false native_light_full_client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private record Fraction(java.math.BigInteger n,java.math.BigInteger d) {
        static final Fraction ONE=new Fraction(java.math.BigInteger.ONE,java.math.BigInteger.ONE);
        Fraction {var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        Fraction add(Fraction b){return new Fraction(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        Fraction subtract(Fraction b){return new Fraction(n.multiply(b.d).subtract(b.n.multiply(d)),d.multiply(b.d));}
        Fraction multiply(Fraction b){return new Fraction(n.multiply(b.n),d.multiply(b.d));}
    }
    private static Fraction fraction(ExactRational r){return new Fraction(r.numerator(),r.denominator());}
    private static Fraction binary(double v) {
        var decimal=new java.math.BigDecimal(v);int scale=decimal.scale();return scale>=0?new Fraction(decimal.unscaledValue(),java.math.BigInteger.TEN.pow(scale))
                :new Fraction(decimal.unscaledValue().multiply(java.math.BigInteger.TEN.pow(-scale)),java.math.BigInteger.ONE);
    }
    private static void cost(CausalJointCapabilityCompiler.Program p,List<Integer> heights) {
        var sample=query(p,heights,WORK).requireComplete();
        check(sample.cells().stream().anyMatch(c->c.intactRock().isPresent())
                &&sample.cells().stream().anyMatch(c->!c.phaseAndSources().geometry().sedimentBulkM3().isZero())
                &&sample.cells().stream().anyMatch(c->c.materialResolution()==CausalJointColumnQuery.MaterialResolution.AIR),"cost sample actually covers intact,positive partial sources and air");
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long id=Thread.currentThread().threadId();
        long[] ns=new long[8],bytes=new long[8];for(int i=0;i<12;i++) {
            long b=bean.getThreadAllocatedBytes(id),t=System.nanoTime();var result=query(p,heights,WORK);consumed=result.requireComplete().fingerprint();
            long elapsed=System.nanoTime()-t,allocated=bean.getThreadAllocatedBytes(id)-b;if(i>=4){ns[i-4]=elapsed;bytes[i-4]=allocated;}
        }
        System.out.println("CONSERVATIVE_JOINT_COLUMN_COST ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)
                +" warmups=4 samples=8 cubes="+heights.size()+" heights="+heights+" complete_footprint_bind_sources_rock_included=true actual_intact_cell=true actual_positive_sediment_cell=true program_precompiled=true"
                +" native_light_full_client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
    private static void profile(CausalJointCapabilityCompiler.Program p,java.nio.file.Path file) throws Exception {
        if(java.nio.file.Files.exists(file))throw new IllegalArgumentException("Recording must not overwrite existing evidence");
        var heights=List.of(1100,1568,1569,1700);cost(p,heights);
        var expected=query(p,heights,WORK).requireComplete().fingerprint();
        try(var recording=new jdk.jfr.Recording()) {
            recording.enable("jdk.ObjectAllocationSample").with("throttle","off").withStackTrace();
            recording.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(1)).withStackTrace();
            recording.start();
            for(int i=0;i<64;i++) {
                var batch=query(p,heights,WORK).requireComplete();consumed=batch.fingerprint();
                check(consumed.equals(expected),"profile retains complete positive-source query identity");
            }
            recording.stop();recording.dump(file);
        }
        var allocation=new TreeMap<String,Long>();var execution=new TreeMap<String,Long>();long samples=0,weight=0,ticks=0;
        try(var input=new jdk.jfr.consumer.RecordingFile(file)) {
            while(input.hasMoreEvents()) {
                var event=input.readEvent();String type=event.getEventType().getName();
                if(!type.equals("jdk.ObjectAllocationSample")&&!type.equals("jdk.ExecutionSample"))continue;
                var stack=event.getStackTrace();if(stack==null)continue;
                String owner="outside_geolab",caller="outside_geolab";
                for(var frame:stack.getFrames()) {
                    String name=frame.getMethod().getType().getName();if(!name.startsWith("com.geolab."))continue;
                    String site=name+"."+frame.getMethod().getName()+":"+frame.getLineNumber();
                    if(owner.equals("outside_geolab"))owner=site;
                    if(!name.endsWith("$Arithmetic")&&!name.endsWith("$Q")&&!name.endsWith("$Bound")){caller=site;break;}
                }
                String site=owner+" | caller="+caller;
                if(type.equals("jdk.ObjectAllocationSample")) {
                    long bytes=event.getLong("weight");samples++;weight+=bytes;allocation.merge(site,bytes,Long::sum);
                }else {ticks++;execution.merge(site,1L,Long::sum);}
            }
        }
        System.out.println("CONSERVATIVE_JOINT_PROFILE queries=64 heights="+heights+" allocation_samples="+samples+" sampled_weight_bytes="+weight
                +" execution_samples="+ticks+" actual_positive_sediment=true source_footprint_bind_rock_included=true upstream_compile=false sampled_not_exact=true"
                +" retained_heap=UNMEASURED native=false client=false complete_visible_chunks_per_second=UNMEASURED");
        allocation.entrySet().stream().sorted(Map.Entry.<String,Long>comparingByValue().reversed()).limit(25)
                .forEach(e->System.out.println("CONSERVATIVE_JOINT_ALLOCATION weight="+e.getValue()+" site="+e.getKey()));
        execution.entrySet().stream().sorted(Map.Entry.<String,Long>comparingByValue().reversed()).limit(25)
                .forEach(e->System.out.println("CONSERVATIVE_JOINT_EXECUTION samples="+e.getValue()+" site="+e.getKey()));
    }
    private static void rejects(Class<? extends Throwable> type,Runnable task) {
        checks++;try{task.run();}catch(Throwable e){if(type.isInstance(e))return;throw e;}throw new AssertionError("Expected "+type.getName());
    }
}
