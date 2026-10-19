package com.geolab.worldgen.metre;

import java.util.*;
import com.geolab.worldgen.v3.StaticBasinSolver;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;
import static com.geolab.worldgen.metre.MetreSurfaceFlowCompiler.*;

/** Synthetic physics-contract regressions; no calibrated natural rates or chunks. */
public final class NativeMetreFluvialBatchTest {
    private static int assertions;
    private static final StagedMetrePatch.Bounds B=new StagedMetrePatch.Bounds(0,-16,81,33);
    private static final int N=2673;
    private static final Parameters P=new Parameters(.04,0,8,.2,1,6);
    private static final Limits L=new Limits(N,16,1000,5_000_000);
    @FunctionalInterface interface Height {double at(int x,int z);}
    private static MetreRegionalEnvironment environment(String id,Height h){var r=MetreRegionalEnvironment.Reference.scientific();var grid=new MetreRegionalEnvironment.Grid(0,-16,405,33,1);var controls=new ArrayList<MetreRegionalEnvironment.Control>();for(int z=-16;z<=16;z++)for(int x=0;x<405;x++)controls.add(new MetreRegionalEnvironment.Control(r.altitude(x<=81?h.at(x,z):x<162?100+4*Math.abs(z):100),.7,.4,.2,.5,.1,.8,20,.0065,1e-7,.3,2.8));return MetreRegionalEnvironment.freeze(91,id,r,grid,controls,2048);}
    private static SpatialMetreMaterialLedger bare(StagedMetrePatch dry){return SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",dry.lineage().orElseThrow().environment().fingerprint(),N,N)));}
    private static StagedMetreHydrology.Parent parent(StagedMetrePatch dry,String id,int sx,int sz,double q){var out=new ArrayList<StagedMetreHydrology.Outlet>();for(int z=-16;z<=16;z++)for(int x=0;x<=80;x++)if(x==0||x==80||z==-16||z==16)out.add(new StagedMetreHydrology.Outlet("p/"+x+"/"+z,x,z,dry.stagedHeight(x,z)));return new StagedMetreHydrology.Parent(id,dry.lineage().orElseThrow().environment().fingerprint(),dry.witness().patchFingerprint(),sx,sz,out,new StaticBasinSolver.WaterBudget(q,0,-100));}
    private static StagedMetreHydrology standing(StagedMetrePatch dry,int x,int z,double q){return StagedMetreHydrology.compile(dry,bare(dry),parent(dry,"basin",x,z,q),N);}
    private static Supply boundary(StagedMetrePatch dry,double q){return new Supply("stream",Origin.BOUNDARY_INFLOW,new Point(0,0),null,q,"surveyed-inflow",dry.lineage().orElseThrow().environment().fingerprint());}
    private static Supply lake(StagedMetrePatch dry,String id,Point start,double q){return new Supply(id,Origin.LAKE_OUTLET,start,"basin",q,"surveyed-lake-outflow",dry.lineage().orElseThrow().environment().fingerprint());}
    private static Result flow(StagedMetrePatch dry,double q){return compile(dry,bare(dry),standing(dry,2,0,0),List.of(boundary(dry,q)),P,L);}
    private static MetreErosionInventory grains(StagedMetrePatch dry){var e=dry.lineage().orElseThrow().environment();var bounds=new StagedMetrePatch.Bounds(300,8,10,5);var host=e.hostPatch(bounds,50);var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(host.stagedHeight(x,z),host.stagedHeight(x,z)-20),"independent-tools",bounds,50);return new MetreErosionInventory(List.of(new MetreErosionInventory.Source("grains",MetreGenerationEvents.incrementalSource(host,raw))));}
    private static MetreFluvialErosion.Abrasion driver(double qs,double capacity,double time,double channel){return new MetreFluvialErosion.Abrasion("stream","grains",qs,capacity,time,100000,channel,0,8);}
    private static MetreFluvialErosion.Plunge plunge(int index,double radius){return new MetreFluvialErosion.Plunge("stream",index,2650,.05,.12,.1,radius,8,32);}
    public static void main(String[] args){independentRectangularOracles();steppedSectionRoots();normalAndDry();bendsAndLimits();stepsAndAbrasion();outlets();wetPoolAndExport();deposition();System.out.println("NATIVE_METRE_FLUVIAL_BATCH_OK assertions="+assertions+" synthetic=true actual_chunks=false");}
    private static StagedMetrePatch oracleBed(String id,int halfBedWidth,double slope){
        var bounds=new StagedMetrePatch.Bounds(0,-12,17,25);
        var grid=new MetreRegionalEnvironment.Grid(0,-12,17,25,1);
        var reference=MetreRegionalEnvironment.Reference.scientific();
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int z=-12;z<=12;z++)for(int x=0;x<=16;x++){
            double bed=100-slope*x+(Math.abs(z)>halfBedWidth?3:0);
            controls.add(new MetreRegionalEnvironment.Control(reference.altitude(bed),.7,.4,.2,.5,.1,.8,20,0,1e-7,.3,2.8));
        }
        return MetreRegionalEnvironment.freeze(91,id,reference,grid,controls,425).hostPatch(bounds,425);
    }
    private static Result oracleFlow(StagedMetrePatch dry,double q,int halfWidth){
        var route=new ArrayList<Point>();for(int x=0;x<=16;x++)route.add(new Point(x,0));
        var supply=new Supply("oracle",Origin.PARENT_RUNOFF,route.get(0),null,q,"independent-rectangular-Manning",dry.lineage().orElseThrow().environment().fingerprint());
        var materials=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry(
                "minecraft:stone",dry.lineage().orElseThrow().environment().fingerprint(),425,425)));
        return compileRouted(dry,materials,null,List.of(supply),new Parameters(.04,0,8,.2,1,halfWidth),
                new Limits(425,1,17,100_000),Map.of(supply.id(),route));
    }
    private static void independentRectangularOracles(){
        // Fixed Manning oracles: A=.5/P=2 and A=7.5/P=16, both at depth .5/slope .01.
        double[] discharges={.4960628287400624,11.314328725847226};
        for(int i=0;i<2;i++){
            var dry=oracleBed("rectangular-oracle-"+i,i==0?0:7,.01);
            var flow=oracleFlow(dry,discharges[i],i==0?6:8);
            var reach=flow.reaches().get(0);
            check(reach.end()==End.PARENT_RECEIVER,"Explicit parent route terminates at its receiver");
            check(reach.samples().size()==17,"Independent oracle observes every route sample");
            for(var sample:reach.samples()){
                check(sample.regime()==Regime.NORMAL,"Rectangular gentle channel normal regime");
                check(sample.width()==(i==0?1:15),"Independent rectangular width");
                check(Math.abs(sample.depth()-.5)<1e-9,"Independent Manning depth");
                check(Math.abs(sample.inflow()-discharges[i])<1e-12&&Math.abs(sample.outflow()-discharges[i])<1e-12&&sample.loss()==0,"Independent no-loss water closure");
            }
            check(Math.abs(reach.delivered()-discharges[i])<1e-12&&reach.lost()==0,"Receiver delivery closure");
            if(i==1)rejectReason(()->oracleFlow(dry,discharges[1],6),"UNCONFINED_SECTION","Support-limited wide channel is UNKNOWN, not physically impossible");
        }
        var flat=oracleBed("flat-bed-unsupported",0,0);
        rejectReason(()->oracleFlow(flat,discharges[0],6),"Parent route must be D4 and strictly downhill on the final bed","Flat bed lacks water-surface boundary support");
        System.out.println("HYDRAULIC_ORACLE_AUDIT narrow_depth=.5 broad_depth=.5 broad_support_unknown=true flat_support_unknown=true backwater_tested=false");
    }
    private static void rejectReason(Runnable action,String reason,String why){
        try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){check(reason.equals(expected.getMessage()),why+": "+expected.getMessage());return;}
        throw new AssertionError("Expected exact rejection reason: "+why);
    }
    private static void steppedSectionRoots(){
        var dry=environment("stepped-roots",(x,z)->100-.08*x+4*Math.abs(z)).hostPatch(B,N);
        double reference=Double.NaN;
        for(double maximumDepth:new double[]{8,8.000002,4.000001}){
            var result=compile(dry,bare(dry),null,List.of(boundary(dry,15)),new Parameters(.04,0,maximumDepth,.2,1,6),L);
            double depth=result.reaches().get(0).samples().get(0).depth();
            check(depth<4,"lowest root below the first bank step");
            check(Math.abs(depth-3.666924980478)<1e-9,"independent narrow-section solution");
            if(Double.isFinite(reference))check(Math.abs(depth-reference)<1e-9,"nonbinding depth ceiling cannot choose another root");
            reference=depth;
        }
        double slope=dry.stagedHeight(0,0)-dry.stagedHeight(1,0);
        double atStep=4/.04*Math.pow(4.0/9,2.0/3)*Math.sqrt(slope);
        var exact=compile(dry,bare(dry),null,List.of(boundary(dry,atStep)),new Parameters(.04,0,4,.2,1,6),L);
        check(Math.abs(exact.reaches().get(0).samples().get(0).depth()-4)<1e-9,"step endpoint remains an admissible root");
        for(double maximumDepth:new double[]{8,8.000002}){
            var critical=compile(dry,bare(dry),null,List.of(boundary(dry,15)),new Parameters(.04,0,maximumDepth,.01,1,6),L);
            check(Math.abs(critical.reaches().get(0).samples().get(0).depth()-Math.cbrt(225/G))<1e-9,"lowest critical root ignores later width jumps");
            var expanded=compile(dry,bare(dry),null,List.of(boundary(dry,35)),new Parameters(.04,0,maximumDepth,.01,1,6),L);
            check(Math.abs(expanded.reaches().get(0).samples().get(0).depth()-(8+Math.cbrt(1225*3/G))/3)<1e-9,"critical root after a width jump uses the expanded section");
        }
        reject(()->compile(dry,bare(dry),null,List.of(boundary(dry,15)),new Parameters(.04,0,3.5,.2,1,6),L),"genuinely insufficient depth still rejects");
        reject(()->compile(dry,bare(dry),null,List.of(boundary(dry,15)),P,new Limits(N,16,1000,10)),"segmented search retains the work budget");
    }
    private static void normalAndDry(){var dry=environment("normal",(x,z)->100-.08*x+4*Math.abs(z)).hostPatch(B,N);var f=flow(dry,5);var r=f.reaches().get(0);check(r.end()==End.BOUNDARY_EXPORT,"actual export");check(r.samples().size()==81,"terminal boundary included");for(var s:r.samples()){check(s.regime()==Regime.NORMAL,"normal only gentle");check(s.depth()>0&&s.width()==1,"actual narrow section");check(Math.abs(s.inflow()-s.outflow()-s.loss())<1e-10,"local water conservation");}check(f.firstAir(1,0)>Math.floor(dry.stagedHeight(1,0))+1,"quantized water");check(flow(dry,.001).firstAir(1,0)==Integer.MIN_VALUE,"no forced subvoxel block");check(flow(dry,0).reaches().get(0).samples().stream().allMatch(s->s.regime()==Regime.DRY),"dry counterexample");var infiltrating=compile(dry,bare(dry),standing(dry,2,0,0),List.of(boundary(dry,.02)),new Parameters(.04,.01,8,.2,1,6),L);check(infiltrating.reaches().get(0).delivered()==0,"infiltrated reaches dry");check(Math.abs(infiltrating.reaches().get(0).lost()-.02)<1e-9,"all loss accounted");var merged=standing(dry,2,0,0).withSurfaceFlow(f);check(merged.stagedColumn(1,0).waterFirstAirY().isPresent(),"native water merge");check(merged.witness().netRecharge()==0,"stream not counted as lake recharge");reject(()->merged.withSurfaceFlow(f),"double merge");reject(()->compile(dry,bare(dry),null,List.of(new Supply("fake",Origin.BOUNDARY_INFLOW,new Point(3,0),null,1,"x",dry.lineage().orElseThrow().environment().fingerprint())),P,L),"interior source");var broad=environment("broad",(x,z)->100-.08*x+.4*Math.abs(z)).hostPatch(B,N);check(flow(broad,5).reaches().get(0).samples().get(0).width()>1,"broad shallow section");var negative=environment("negative",(x,z)->-1100-.08*x+4*Math.abs(z)).hostPatch(B,N);check(flow(negative,5).firstAir(1,0)<0,"negative raw Y supported");check(f.fingerprint().equals(flow(dry,5).fingerprint()),"stable flow fingerprint");reject(()->compile(dry,bare(dry),null,List.of(boundary(dry,100000)),P,L),"no unconfined forced flow");}
    private static void bendsAndLimits(){
        var path=new ArrayList<Point>();for(int x=0;x<=10;x++)path.add(new Point(x,0));for(int z=1;z<=3;z++)path.add(new Point(10,z));for(int x=11;x<=30;x++)path.add(new Point(x,3));for(int z=2;z>=-2;z--)path.add(new Point(30,z));for(int x=31;x<=80;x++)path.add(new Point(x,-2));
        var dry=environment("surveyed-bends",(x,z)->{int nearest=0,distance=Integer.MAX_VALUE;for(int k=0;k<path.size();k++){int d=Math.abs(x-path.get(k).x())+Math.abs(z-path.get(k).z());if(d<distance){distance=d;nearest=k;}}return 100-.08*nearest+4*distance;}).hostPatch(B,N);
        var f=flow(dry,.2);check(f.reaches().get(0).samples().stream().map(Sample::point).toList().equals(path),"actual surveyed bends followed without synthetic sine");
        reject(()->compile(dry,bare(dry),null,List.of(boundary(dry,5)),P,new Limits(N,16,3,500000)),"incomplete path rejects");
        reject(()->compile(dry,bare(dry),null,List.of(boundary(dry,5)),P,new Limits(N,16,1000,3)),"fixed work budget rejects");
        var other=environment("other-dry",(x,z)->99-.08*x+4*Math.abs(z)).hostPatch(B,N);reject(()->compile(other,bare(other),standing(dry,2,0,0),List.of(boundary(other,5)),P,L),"stale diagnostic water rejects");
    }
    private static double step(int x,int z){return 100-.06*x-(x>=25?6:0)-(x>=50?4:0)+4*Math.abs(z);}
    private static void stepsAndAbrasion(){var dry=environment("steps",NativeMetreFluvialBatchTest::step).hostPatch(B,N);var f=flow(dry,30);check(f.reaches().get(0).samples().stream().filter(s->s.regime()==Regime.OVERFALL_CRITICAL_PROXY).count()==2,"two surveyed falls");check(f.firstAir(25,0)>Math.floor(dry.stagedHeight(25,0))+2,"attached voxel fall curtain retained");var s=f.reaches().get(0).samples().get(24);double area=s.inflow()/s.velocity();check(Math.abs(s.inflow()-Math.sqrt(G*area*area*area/s.width()))<1e-8,"critical nonrectangular section");var result=MetreFluvialErosion.compile(f,grains(dry),List.of(driver(2,10,20,.05)),List.of(plunge(24,5)),L);var pool=result.pools().get(0);check(pool.state()==MetreFluvialErosion.PoolState.ERODED,"actual abrasive pool");check(pool.impactX()>25&&pool.impactVelocity()>0&&pool.jetRadius()>0,"trajectory determines receiver");check(pool.removedContinuousVolume()>0&&result.incrementalRemovedBlocks()>0,"measured erosion");check(result.dry().stagedHeight(24,0)==dry.stagedHeight(24,0),"brink not imaginary pit rim");var channelOnly=MetreFluvialErosion.compile(f,grains(dry),List.of(driver(2,10,20,.05)),List.of(),L);check(result.dry().stagedHeight(30,1)==channelOnly.dry().stagedHeight(30,1),"pool does not cut banks above receiver floor");for(int z=-16;z<=16;z++)for(int x=0;x<=80;x++){check(result.dry().stagedHeight(x,z)<=dry.stagedHeight(x,z),"cut only");check(result.dry().stagedHostHeight(x,z)==dry.stagedHostHeight(x,z),"shared host retained");}check(result.measuredSource("cut",B,N).solidCubicMetres()==result.incrementalRemovedBlocks(),"increment excludes earlier host relief");var noTools=MetreFluvialErosion.compile(f,grains(dry),List.of(driver(0,10,20,.05)),List.of(plunge(24,5)),L);check(noTools.incrementalRemovedBlocks()==0&&noTools.pools().get(0).state()==MetreFluvialErosion.PoolState.NO_ABRASIVE_TOOLS,"no tools no pit");var covered=MetreFluvialErosion.compile(f,grains(dry),List.of(driver(10,10,20,.05)),List.of(plunge(24,5)),L);check(covered.incrementalRemovedBlocks()==0&&covered.pools().get(0).state()==MetreFluvialErosion.PoolState.COVERED,"overloaded cover no pit");var dryFall=MetreFluvialErosion.compile(flow(dry,0),grains(dry),List.of(driver(2,10,20,.05)),List.of(plunge(24,5)),L);check(dryFall.incrementalRemovedBlocks()==0&&dryFall.pools().get(0).state()==MetreFluvialErosion.PoolState.NO_WATER,"dry hanging step no waterfall");reject(()->MetreFluvialErosion.compile(f,grains(dry),List.of(driver(100,200,20,.05)),List.of(),L),"abrasive stock cannot be invented");var wider=MetreFluvialErosion.compile(f,grains(dry),List.of(driver(2,10,20,.05)),List.of(plunge(24,12)),L);check(Math.abs(wider.pools().get(0).removedContinuousVolume()-pool.removedContinuousVolume())<1e-9,"search radius not target pit radius");}
    private static void outlets(){var dry=environment("lake-outlet",(x,z)->x<=25?100+.04*((x-15)*(x-15)+z*z):104-.12*(x-25)+4*Math.abs(z)).hostPatch(B,N);var water=standing(dry,12,0,8);check(water.solution().surfaceOutflow()==8,"actual lake flow budget");var out=lake(dry,"outlet",new Point(25,0),8);var f=compile(dry,bare(dry),water,List.of(out),P,L);check(f.reaches().get(0).end()==End.BOUNDARY_EXPORT,"lake to downstream");check(f.reaches().get(0).samples().get(0).next().equals(new Point(26,0)),"not routed into source lake");var ports=observePorts(water,.5,L);check(ports.stream().anyMatch(p->p.active())&&ports.stream().anyMatch(p->!p.active()),"active and near-height potential sills distinct");reject(()->compile(dry,bare(dry),water,List.of(out,lake(dry,"duplicate",new Point(25,0),1)),P,L),"cumulative outflow cannot duplicate budget");reject(()->compile(dry,bare(dry),water,List.of(lake(dry,"high",new Point(25,1),1)),P,L),"near sill is not active outlet");var equal=environment("two-sills",(x,z)->x<25?100+.02*((x-15)*(x-15)+z*z):102.32-.1*(x-25)+4*Math.abs(Math.abs(z)-4)).hostPatch(B,N);var w=standing(equal,15,0,12);var supplies=List.of(lake(equal,"north",new Point(25,4),6),lake(equal,"south",new Point(25,-4),6));check(compile(equal,bare(equal),w,supplies,P,L).reaches().size()==2,"equal-sill split");var reversed=new ArrayList<>(supplies);Collections.reverse(reversed);check(compile(equal,bare(equal),w,supplies,P,L).fingerprint().equals(compile(equal,bare(equal),w,reversed,P,L).fingerprint()),"order invariant sill allocation");
        var a=new MetreFluvialErosion.Abrasion("outlet","grains",.5,5,1,10000,.05,0,4);
        var incised=MetreFluvialErosion.compile(f,grains(dry),List.of(a),List.of(),L);check(incised.dry().stagedHeight(25,0)<104,"actual sill incision");check(standing(incised.dry(),12,0,8).solution().waterLevel()<water.solution().waterLevel(),"head recomputed after sill incision");reject(()->StagedMetreHydrology.compile(incised.dry(),parent(dry,"basin",12,0,8),N),"old dry parent rejected");
        var small=environment("small-drop",(x,z)->100-.06*x-(x>=25?1.2:0)+4*Math.abs(z)).hostPatch(B,N);check(flow(small,.5).reaches().get(0).samples().stream().filter(v->v.regime()==Regime.OVERFALL_CRITICAL_PROXY).count()==1,"small supplied drop");
    }
    private static MetreLakeFloorCompiler.ExportIntent export(StagedMetrePatch dry,Point start,MetreSurfaceFlowCompiler.Result f,double cap){return new MetreLakeFloorCompiler.ExportIntent("cut",start,new Point(80,0),new Point(81,0),dry.lineage().orElseThrow().environment().height(81,0),dry.lineage().orElseThrow().environment().fingerprint(),Optional.of(new MetreFluvialSedimentRouting.HydraulicExport(f,cap,20,"measured residual after tools")));}
    private static MetreLakeFloorCompiler.Result settle(StagedMetrePatch dry,MetreErosionInventory inventory,List<MetreLakeFloorCompiler.Body> bodies,List<MetreLakeFloorCompiler.ExportIntent> exports){return MetreLakeFloorCompiler.compile(dry,inventory,bodies,List.of(),exports,N,16,1000,5_000_000,5_000_000);}
    private static void wetPoolAndExport(){var dry=environment("wet-pool",NativeMetreFluvialBatchTest::step).hostPatch(B,N);var eroded=MetreFluvialErosion.compile(flow(dry,30),grains(dry),List.of(driver(2,10,50,0)),List.of(plunge(24,5)),L);var after=eroded.dry();var source=eroded.measuredSource("cut",B,N);var inventory=new MetreErosionInventory(List.of(source));var water=standing(after,30,0,30);check(water.solution().waterCells().cardinality()>0,"new depression receives actual head");var supplies=List.of(boundary(after,30),lake(after,"pool-exit",new Point(31,0),30));var f=compile(after,bare(after),water,supplies,P,L);check(f.reaches().stream().anyMatch(r->r.end()==End.LAKE_INLET),"stream enters receiving pool");var port=export(after,new Point(30,0),f,10);var floor=settle(after,inventory,List.of(),List.of(port));var balance=floor.balances().get("cut");check(balance.measuredSolid()==source.solidCubicMetres()&&balance.exportedSolid()==source.solidCubicMetres(),"all new pool stock exported exactly once");reject(()->settle(after,inventory,List.of(),List.of(export(after,new Point(30,0),f,.001))),"insufficient receiver capacity");var finished=MetreFluvialBatchCompiler.finish(eroded,floor,List.of(parent(after,"basin",30,0,30)),supplies,P,L,.5,4,N*4L);check(finished.pools().stream().anyMatch(MetreFluvialBatchCompiler.ObservedPool::usableWetErodedPool),"F19 needs actual cut plus supplied wet pool");check(finished.water().surfaceFlow().isPresent(),"stream in final water artifact");var candidate=finished.candidate("slot","fluvial");check(candidate.lineage().contains(MetreGenerationEvents.Stage.FLUVIAL_DRIVER)&&candidate.lineage().contains(MetreGenerationEvents.Stage.FLUVIAL_DRY)&&candidate.lineage().contains(MetreGenerationEvents.Stage.SURFACE_FLOW),"executed events bind candidate");var seen=new HashSet<String>();for(var node:candidate.lineage().nodes()){check(seen.containsAll(node.parents()),"DAG actual parents before child");seen.add(node.id());}check(candidate.lineage().nodes().stream().anyMatch(n->n.id().equals(source.patch().lineage().orElseThrow().focus())),"incremental source proof retained");
        var common=after.lineage().orElseThrow().environment();var slots=new ArrayList<SpatialMetrePlanCompiler.Slot>();var candidates=new ArrayList<SpatialMetrePlanCompiler.Geometry>();
        for(int k=0;k<5;k++){var bounds=new StagedMetrePatch.Bounds(k*81,-16,81,33);String id="fluvial/"+k;slots.add(new SpatialMetrePlanCompiler.Slot(id,bounds));if(k==0)candidates.add(finished.candidate(id,"funded-flow"));else{var host=common.hostPatch(bounds,N);candidates.add(new SpatialMetrePlanCompiler.Geometry(id,"host",host,null,bare(host)));}}
        var domain=new SpatialMetrePlanCompiler.Parent("finite-fluvial",new StagedMetrePatch.Bounds(0,-16,405,33),"complete synthetic support","independent recharge evidence",slots);
        var frozen=SpatialMetrePlanCompiler.freeze(common,10000,"fluvial-batch",new SpatialMetrePlanCompiler.Criteria(20,1),List.of(domain),inventory);var approved=frozen.compile(candidates);
        check(approved.result().status()==com.geolab.worldgen.exhibit.ExhibitSelection.Status.FEASIBLE_FOR_POOL,"finite 3:2 candidate approval");
        var reader=NativeMetreColumnSource.bind(approved.world(),approved.contract(),approved.provider(),approved.bindings());check(reader.column(30,0).waterFirstAirY().isPresent(),"approved native reader carries pool water");check(reader.column(25,0).waterFirstAirY().isPresent(),"approved native reader carries stream curtain");
        check(approved.eventTree().orElseThrow().contains(MetreGenerationEvents.Stage.SURFACE_FLOW),"approved event tree retains surface flow");
        approved.provider().publishFailure(approved.world(),approved.contract(),new com.geolab.worldgen.exhibit.ExhibitSelection.Result(com.geolab.worldgen.exhibit.ExhibitSelection.Status.MODEL_INVALID,Map.of(),null,0,"revoked"),"revoked");reject(()->reader.column(30,0),"live revocation prevents further reads");
    }
    private static void deposition(){var dry=environment("deposition",(x,z)->100-.08*x+4*Math.abs(z)).hostPatch(B,N);var a=new MetreFluvialErosion.Abrasion("stream","grains",1,10,20,10000,.05,0,4);var eroded=MetreFluvialErosion.compile(flow(dry,5),grains(dry),List.of(a),List.of(),L);var after=eroded.dry();var up=eroded.measuredSource("up",new StagedMetrePatch.Bounds(0,-16,6,33),198);var down=eroded.measuredSource("down",new StagedMetrePatch.Bounds(6,-16,75,33),2475);var inventory=new MetreErosionInventory(List.of(up,down));var body=new MetreLakeFloorCompiler.Body("local-cover",after.witness().patchFingerprint(),MetreLakeFloorCompiler.Kind.THIN_COVER,"up",new Point(0,0),new MetreDebrisGeometry.Footprint(new Point(75,0),0,1,.5,MetreDebrisGeometry.Shape.APRON),.03,0,SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,after.lineage().orElseThrow().environment().fingerprint(),Optional.empty());var f=flow(after,5);var template=export(after,new Point(25,0),f,10);var port=new MetreLakeFloorCompiler.ExportIntent("down",template.sourceStart(),template.boundary(),template.receiver(),template.receiverBedY(),template.conditionsFingerprint(),template.hydraulic());var floor=settle(after,inventory,List.of(body),List.of(port));check(floor.balances().get("up").depositedSolid()>0,"measured local deposition");check(floor.balances().get("down").exportedSolid()>0,"remaining sediment exported");for(var bal:floor.balances().values())check(bal.measuredSolid()==bal.depositedSolid()+bal.exportedSolid(),"deposit export closure");reject(()->standing(after,2,0,0).requireMaterials(floor.materials()),"old water cannot ignore deposit bed");var parent=parent(after,"basin",2,0,0);var finished=MetreFluvialBatchCompiler.finish(eroded,floor,List.of(parent),List.of(boundary(after,5)),P,L,.5,4,N*4L);check(finished.water().stagedColumn(75,0).solidTopY()==(int)Math.floor(floor.materials().finalSurfaceY(after,75,0)),"final native solid includes deposition");}
    private static void check(boolean condition,String message){assertions++;if(!condition)throw new AssertionError(message);}
    private static void reject(Runnable action,String message){assertions++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){return;}throw new AssertionError("Expected rejection: "+message);}
}
