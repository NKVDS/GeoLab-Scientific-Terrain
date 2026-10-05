package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.*;
import static com.geolab.worldgen.metre.MetreDebrisBatchCompiler.*;

/** Synthetic frozen parents exercise transport/material integration, not game blocks or group completion. */
public final class NativeMetreDebrisBatchTest {
    private static int assertions;
    private static final StagedMetrePatch.Bounds SUPPORT=new StagedMetrePatch.Bounds(-12,-16,85,49);
    private static final int COLUMNS=85*49;
    public static void main(String[] args) {
        boundedRouting();
        var base=base();var bodies=bodies(base);
        var complete=MetreDebrisBatchCompiler.compile(base,request(base,bodies,exports(base),1_000_000));
        supplyAndSettlement(base,complete);
        determinismAndProvenance(base,bodies,complete);
        rejectedCandidates(base,bodies,complete);
        nativeApproval(base,complete);
        System.out.println("NATIVE_METRE_DEBRIS_BATCH_OK assertions="+assertions
                +" scope=S03,S17,S27,S28,S29,F07,F08,F09,F37 synthetic_parents=true actual_chunks=false");
    }
    private static double height(int x,int z){return 2400-2*Math.min(x,12)-.25*Math.max(0,x-12)+.5*z*z;}
    private static StagedMetrePatch base(){return StagedMetrePatch.sampleFinalDry((x,z)->{
        double h=height(x,z);return new StagedMetrePatch.DryColumn(h+100,h);
    },"synthetic-prior-valley-erosion",SUPPORT,COLUMNS);}
    private static Footprint footprint(int x,int z,double length,double width,Shape shape){return new Footprint(new Point(x,z),0,length,width,shape);}
    private static List<MetreDebrisDetachment.Proposal> sources(StagedMetrePatch base){
        String fp=base.witness().patchFingerprint();
        return List.of(new MetreDebrisDetachment.Proposal("left",fp,"synthetic-fracture-left",footprint(0,-7,5,4,Shape.SOURCE_SCAR),6,
                        Optional.of(new MetreDebrisDetachment.Shoulder(new Point(-9,-7),10))),
                new MetreDebrisDetachment.Proposal("right",fp,"synthetic-fracture-right",footprint(0,7,5,4,Shape.SOURCE_SCAR),5,Optional.empty()));
    }
    private static MetreValleyNetwork valley(){
        var nodes=List.of(new MetreValleyNetwork.Node("up",new MetreValleyNetwork.Point(12,0),2376,10000,.6,1,0),
                new MetreValleyNetwork.Node("out",new MetreValleyNetwork.Point(72,0),2361,10000,.6,1,0));
        return new MetreValleyNetwork(nodes,List.of(new MetreValleyNetwork.Reach("receiver","up","out",
                List.of(nodes.get(0).position(),nodes.get(1).position()))),new MetreValleyNetwork.Settings(1000,4000,.1,5,8,500000),"synthetic-host");
    }
    private static Body body(StagedMetrePatch base,String id,Shape shape,double thick,SpatialMetreMaterialLedger.DepositMaterial material,
                             List<Feed> feeds,Optional<ValleyContext> valley,double relief){
        return new Body(id,base.witness().patchFingerprint(),shape,thick,shape==Shape.ANGULAR_BLOCK?0:.35,material,feeds,valley,relief,4);
    }
    private static List<Body> bodies(StagedMetrePatch base){
        var network=valley();String fp=base.witness().patchFingerprint();
        return List.of(body(base,"cone",Shape.CONE,3,SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,
                        List.of(new Feed("left",footprint(20,-2,4,2,Shape.CONE))),Optional.empty(),0),
                body(base,"apron",Shape.APRON,2.5,SpatialMetreMaterialLedger.DepositMaterial.COARSE_DIRT,
                        List.of(new Feed("left",footprint(30,-2,6,3,Shape.APRON)),new Feed("right",footprint(30,2,6,3,Shape.APRON))),Optional.empty(),0),
                body(base,"block-a",Shape.ANGULAR_BLOCK,4,SpatialMetreMaterialLedger.DepositMaterial.ANDESITE,
                        List.of(new Feed("left",footprint(40,-3,1.5,.8,Shape.ANGULAR_BLOCK))),Optional.empty(),0),
                body(base,"block-b",Shape.ANGULAR_BLOCK,3,SpatialMetreMaterialLedger.DepositMaterial.ANDESITE,
                        List.of(new Feed("left",footprint(48,-3,1.5,.8,Shape.ANGULAR_BLOCK))),Optional.empty(),0),
                body(base,"tongue",Shape.CONFINED_TONGUE,2.5,SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,
                        List.of(new Feed("right",footprint(46,0,7,2,Shape.CONFINED_TONGUE))),
                        Optional.of(new ValleyContext(fp,network,"receiver",(46.-12)/60)),1),
                body(base,"fill",Shape.VALLEY_FILL,1.5,SpatialMetreMaterialLedger.DepositMaterial.CLAY,
                        List.of(new Feed("left",footprint(60,0,3,3,Shape.VALLEY_FILL))),
                        Optional.of(new ValleyContext(fp,network,"receiver",(60.-12)/60)),0));
    }
    private static List<ExportIntent> exports(StagedMetrePatch base){
        var port=new BoundaryPort("observed-port",base.witness().patchFingerprint(),new Point(72,0),new Point(73,0),height(73,0),"synthetic-outside-host");
        return List.of(new ExportIntent("left",port),new ExportIntent("right",port));
    }
    private static Request request(StagedMetrePatch base,List<Body> bodies,List<ExportIntent> exports,long edges){
        return new Request(sources(base),bodies,exports,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","synthetic-substrate",COLUMNS,COLUMNS)),
                5000,8,16,1000,100000,256,edges);
    }
    private static void supplyAndSettlement(StagedMetrePatch base,Result result){
        check(result.settlements().size()==6,"all six explicit recipient proposals have actual intervals");
        check(result.exports().size()==2,"independently measured residual reaches actual boundary");
        for(var source:result.detachment().sources()){
            long measured=0;var b=source.measured().patch().bounds();
            for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++){
                int ax=b.minX()+x,az=b.minZ()+z;
                measured+=(long)Math.floor(base.stagedHeight(ax,az))-(long)Math.floor(result.dry().stagedHeight(ax,az));
                check(source.measured().patch().stagedHostHeight(ax,az)==base.stagedHeight(ax,az),"incremental donor host is previous final surface");
                check(result.dry().stagedHostHeight(ax,az)==base.stagedHostHeight(ax,az),"global candidate retains original host");
            }
            check(measured==source.measured().solidCubicMetres()&&measured<100*b.width()*b.depth(),"old valley erosion is not credited again");
            var balance=result.balances().get(source.proposal().id());
            check(balance.measuredSolid()==measured&&balance.measuredSolid()==balance.depositedSolid()+balance.exportedSolid()
                    &&balance.unplacedSolid()==0,"exact solid conservation including residual export");
        }
        check(result.dry().stagedHeight(-9,-7)==base.stagedHeight(-9,-7),"surviving native summit is uncut");
        long occupied=0,bulk=0;
        for(int z=SUPPORT.minZ();z<SUPPORT.minZ()+SUPPORT.depth();z++)for(int x=SUPPORT.minX();x<SUPPORT.minX()+SUPPORT.width();x++){
            var layers=result.materials().layersAt(x,z);
            if(layers.isEmpty())continue;occupied++;
            check(layers.size()==1,"single owned interval prevents mixed-source overlap");
            var layer=layers.get(0);
            check(layer.minY()==Math.floor(result.dry().stagedHeight(x,z))+1,"native interval joins actual final dry floor");
            bulk+=layer.maxY()-layer.minY()+1;
        }
        check(occupied==result.settlements().stream().mapToLong(Settlement::occupiedColumns).sum(),"reported bodies count actual occupied columns");
        check(bulk==result.settlements().stream().mapToLong(Settlement::bulkCubicMetres).sum(),"debits match integer intervals");
        for(var settlement:result.settlements())for(var route:settlement.routes())assertRoute(result.dry(),route);
        for(var export:result.exports())assertRoute(result.dry(),export.route());
        result.candidate("slot/0","native-debris",null);assertions++;
    }
    private static void assertRoute(StagedMetrePatch dry,MetreDebrisRouting.Result route){
        check(route.status()==MetreDebrisRouting.Status.FOUND&&route.dryFingerprint().equals(dry.witness().patchFingerprint()),"route binds exact post-detachment host");
        for(int i=1;i<route.points().size();i++){
            var a=route.points().get(i-1);var b=route.points().get(i);
            check(dry.stagedHeight(a.x(),a.z())>=dry.stagedHeight(b.x(),b.z()),"every real transport edge descends or stays level");
        }
    }
    private static void determinismAndProvenance(StagedMetrePatch base,List<Body> bodies,Result result){
        var repeated=MetreDebrisBatchCompiler.compile(base,request(base,bodies,exports(base),1_000_000));
        check(repeated.transportFingerprint().equals(result.transportFingerprint())&&repeated.materials().fingerprint().equals(result.materials().fingerprint()),"repeat compilation has no object-identity fingerprint");
        var reversed=new ArrayList<Body>();
        for(var body:bodies){var feeds=new ArrayList<>(body.feeds());Collections.reverse(feeds);
            reversed.add(new Body(body.id(),body.parentDryFingerprint(),body.shape(),body.maximumThicknessMetres(),body.voidFraction(),body.material(),feeds,body.valley(),body.minimumConfinementReliefMetres(),body.maximumArrivalGradient()));}
        Collections.reverse(reversed);var req=request(base,reversed,exports(base),1_000_000);
        var sourceOrder=new ArrayList<>(req.sources());Collections.reverse(sourceOrder);var exportOrder=new ArrayList<>(req.exports());Collections.reverse(exportOrder);
        var reordered=MetreDebrisBatchCompiler.compile(base,new Request(sourceOrder,req.bodies(),exportOrder,req.substrateMaterials(),req.maximumColumns(),req.maximumSources(),req.maximumBodies(),req.maximumSourceColumns(),req.maximumBodyColumnVisits(),req.maximumRouteSteps(),req.maximumRouteEdges()));
        check(reordered.transportFingerprint().equals(result.transportFingerprint())&&reordered.materials().fingerprint().equals(result.materials().fingerprint()),"source/body/feed order cannot alter ownership or approval witness");
        var tiny=body(base,"smaller-cone",Shape.CONE,1.1,SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,
                List.of(new Feed("left",footprint(20,-2,4,2,Shape.CONE))),Optional.empty(),0);
        var less=MetreDebrisBatchCompiler.compile(base,request(base,List.of(tiny),exports(base),1_000_000));
        check(less.dry().witness().equals(result.dry().witness()),"recipient demand does not influence frozen source cuts");
        check(less.balances().get("left").measuredSolid()==result.balances().get("left").measuredSolid()
                &&less.balances().get("left").exportedSolid()>result.balances().get("left").exportedSolid(),"smaller deposit leaves more independently measured export");
        var port=exports(base).get(0).port();var changed=new BoundaryPort(port.id(),port.parentDryFingerprint(),port.inside(),port.outside(),port.frozenOutsideSurfaceY(),"different-observed-host-evidence");
        var different=MetreDebrisBatchCompiler.compile(base,request(base,bodies,List.of(new ExportIntent("left",changed),new ExportIntent("right",changed)),1_000_000));
        check(different.dry().witness().equals(result.dry().witness())&&!different.transportFingerprint().equals(result.transportFingerprint())
                &&!different.materials().fingerprint().equals(result.materials().fingerprint()),"external route evidence enters existing approval material identity");
    }
    private static void rejectedCandidates(StagedMetrePatch base,List<Body> bodies,Result result){
        var unplaced=MetreDebrisBatchCompiler.compile(base,request(base,bodies,List.of(),1_000_000));
        rejects(()->unplaced.candidate("s","a",null),"unplaced debris cannot approve an isolated scar");
        rejectsContaining(()->MetreDebrisBatchCompiler.compile(base,request(base,bodies,exports(base),1)),"SEARCH_EXHAUSTED_UNKNOWN");
        var huge=body(base,"too-much",Shape.CONE,10,SpatialMetreMaterialLedger.DepositMaterial.ANDESITE,
                List.of(new Feed("left",footprint(35,0,10,8,Shape.CONE))),Optional.empty(),0);
        rejectsContaining(()->MetreDebrisBatchCompiler.compile(base,request(base,List.of(huge),exports(base),1_000_000)),"Insufficient measured source");
        var uphill=body(base,"uphill",Shape.CONE,3,SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,
                List.of(new Feed("left",footprint(-9,20,2,2,Shape.CONE))),Optional.empty(),0);
        rejectsContaining(()->MetreDebrisBatchCompiler.compile(base,request(base,List.of(uphill),exports(base),1_000_000)),"NO_ROUTE_IN_SUPPORT");
        var source=sources(base).get(0);
        rejects(()->MetreDebrisDetachment.freeze(base,List.of(source,new MetreDebrisDetachment.Proposal("overlap",source.parentDryFingerprint(),"e",source.scar(),5,Optional.empty())),8,5000,1000),"different source names cannot duplicate support");
        rejects(()->MetreDebrisDetachment.freeze(base,List.of(new MetreDebrisDetachment.Proposal("wrong","stale","e",source.scar(),5,Optional.empty())),8,5000,1000),"stale source parent");
        rejects(()->MetreDebrisDetachment.freeze(base,List.of(new MetreDebrisDetachment.Proposal("wrong",source.parentDryFingerprint(),"e",source.scar(),5,
                Optional.of(new MetreDebrisDetachment.Shoulder(new Point(20,-7),1)))),8,5000,1000),"shoulder requires a surviving higher native summit");
        var flat=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(100.5,100.5),"fractional-host",SUPPORT,COLUMNS);
        rejects(()->MetreDebrisDetachment.freeze(flat,List.of(new MetreDebrisDetachment.Proposal("dust",flat.witness().patchFingerprint(),"e",source.scar(),.0001,Optional.empty())),8,5000,1000),"sub-block donor cannot create stock");
        rejects(()->body(base,"apron",Shape.APRON,3,SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,List.of(new Feed("left",footprint(20,0,3,3,Shape.APRON))),Optional.empty(),0),"apron needs distinct actual feeders");
        rejects(()->body(base,"fill",Shape.VALLEY_FILL,3,SpatialMetreMaterialLedger.DepositMaterial.CLAY,List.of(new Feed("left",footprint(20,0,3,3,Shape.VALLEY_FILL))),Optional.empty(),0),"valley name cannot replace context");
        Body tongue=bodies.stream().filter(b->b.shape()==Shape.CONFINED_TONGUE).findFirst().orElseThrow();
        var unconfined=new Body(tongue.id(),tongue.parentDryFingerprint(),tongue.shape(),tongue.maximumThicknessMetres(),tongue.voidFraction(),tongue.material(),tongue.feeds(),tongue.valley(),100,4);
        rejects(()->MetreDebrisBatchCompiler.compile(base,request(base,List.of(unconfined),exports(base),1_000_000)),"observed walls must contain proposed tongue");
        Body cone=bodies.stream().filter(b->b.shape()==Shape.CONE).findFirst().orElseThrow();
        var overlapping=new Body("overlapping-cone",cone.parentDryFingerprint(),cone.shape(),cone.maximumThicknessMetres(),cone.voidFraction(),cone.material(),cone.feeds(),cone.valley(),0,4);
        rejectsContaining(()->MetreDebrisBatchCompiler.compile(base,request(base,List.of(cone,overlapping),exports(base),1_000_000)),"overlapping");
        rejectsContaining(()->MetreDebrisBatchCompiler.compile(base,request(base,List.of(cone,cone),exports(base),1_000_000)),"Duplicate body");
        var invisible=new Body("invisible",cone.parentDryFingerprint(),cone.shape(),.000001,cone.voidFraction(),cone.material(),cone.feeds(),cone.valley(),0,4);
        // Separate fractional base prevents an infinitesimal addition at an exact integer from adding a block.
        var shifted=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(height(x,z)+100.1,height(x,z)+.1),"fractional-valley",SUPPORT,COLUMNS);
        invisible=new Body(invisible.id(),shifted.witness().patchFingerprint(),invisible.shape(),invisible.maximumThicknessMetres(),invisible.voidFraction(),invisible.material(),invisible.feeds(),invisible.valley(),0,4);
        final Body subBlock=invisible;
        rejectsContaining(()->MetreDebrisBatchCompiler.compile(shifted,request(shifted,List.of(subBlock),exports(shifted),1_000_000)),"below block resolution");
        var steep=new Body(cone.id(),cone.parentDryFingerprint(),cone.shape(),cone.maximumThicknessMetres(),cone.voidFraction(),cone.material(),cone.feeds(),cone.valley(),0,0);
        rejects(()->MetreDebrisBatchCompiler.compile(base,request(base,List.of(steep),exports(base),1_000_000)),"declared stopping slope is checked on arrival");
        var port=exports(base).get(0).port();
        var fake=new BoundaryPort("fake",port.parentDryFingerprint(),new Point(40,0),new Point(41,0),height(41,0),"e");
        rejects(()->MetreDebrisBatchCompiler.compile(base,request(base,bodies,List.of(new ExportIntent("left",fake)),1_000_000)),"export must actually cross support boundary");
        var high=new BoundaryPort("high",port.parentDryFingerprint(),port.inside(),port.outside(),3000,"e");
        rejects(()->MetreDebrisBatchCompiler.compile(base,request(base,bodies,List.of(new ExportIntent("left",high)),1_000_000)),"external outlet cannot climb");
        var conflict=new BoundaryPort(port.id(),port.parentDryFingerprint(),port.inside(),port.outside(),port.frozenOutsideSurfaceY(),"conflict");
        rejects(()->MetreDebrisBatchCompiler.compile(base,request(base,bodies,List.of(new ExportIntent("left",port),new ExportIntent("right",conflict)),1_000_000)),"shared port evidence must agree");
        var req=request(base,bodies,exports(base),1_000_000);
        rejects(()->MetreDebrisBatchCompiler.compile(base,new Request(req.sources(),req.bodies(),req.exports(),req.substrateMaterials(),5000,8,16,1000,1,256,1_000_000)),"body survey cannot truncate support");
        List<StagedMetreHydrology.Outlet> openBoundary=new ArrayList<>();
        for(int z=-16;z<=32;z++)for(int x=-12;x<=72;x++)if(z==-16||z==32||x==-12||x==72)
            openBoundary.add(new StagedMetreHydrology.Outlet("open/"+x+"/"+z,x,z,height(x,z)));
        var stale=StagedMetreHydrology.compile(base,new StagedMetreHydrology.Parent("water","zero-budget",base.witness().patchFingerprint(),40,0,
                openBoundary,new StaticBasinSolver.WaterBudget(0,0,2300)),5000);
        rejects(()->result.candidate("s","a",stale),"pre-detachment water is stale even with zero wet columns");
        check(base.witness().patchFingerprint().equals(base().witness().patchFingerprint()),"failed proposals never mutate parent");
    }
    private static void nativeApproval(StagedMetrePatch base,Result result){
        List<SpatialMetrePlanCompiler.Slot> slots=new ArrayList<>();List<SpatialMetrePlanCompiler.Geometry> candidates=new ArrayList<>();
        for(int i=0;i<5;i++){
            var b=new StagedMetrePatch.Bounds(SUPPORT.minX()+i*85,SUPPORT.minZ(),85,49);String slot="slot/"+i;
            slots.add(new SpatialMetrePlanCompiler.Slot(slot,b));
            if(i==0){candidates.add(result.candidate(slot,"debris",null));continue;}
            final int index=i;
            var dry=StagedMetrePatch.sampleFinalDry((x,z)->{double h=2000+(index==1?.2*(x-b.minX()):0);return new StagedMetrePatch.DryColumn(h,h);},"control/"+i,b,COLUMNS);
            candidates.add(new SpatialMetrePlanCompiler.Geometry(slot,"control/"+i,dry,null,SpatialMetreMaterialLedger.forPatch(dry,
                    List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","control-material/"+i,COLUMNS,COLUMNS)),List.of())));
        }
        var domain=new SpatialMetrePlanCompiler.Parent("domain",new StagedMetrePatch.Bounds(-12,-16,425,49),"synthetic-catchment","synthetic-dry",slots);
        var frozen=SpatialMetrePlanCompiler.freeze(505,-2048,6144,10000,"synthetic-debris-deps",new SpatialMetrePlanCompiler.Criteria(8,1),List.of(domain),result.detachment().inventory());
        var compilation=frozen.compile(candidates);
        check(compilation.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"incremental donors pass existing spatial approval without weakening geometry contract");
        var reader=NativeMetreColumnSource.bind(compilation.world(),compilation.contract(),compilation.provider(),compilation.bindings());
        int actualDeposits=0;
        for(int z=-16;z<=32;z++)for(int x=-12;x<=72;x++){
            var column=reader.column(x,z);
            check(column.solidTopY()==Math.floor(result.materials().finalSurfaceY(result.dry(),x,z)),"approved reader publishes actual funded top");
            if(!column.deposits().isEmpty()){
                actualDeposits++;check(column.deposits().equals(result.materials().layersAt(x,z)),"typed funded interval survives approval binding");
            }
        }
        check(actualDeposits>0,"deposits enter native publication reader");
    }
    private static void boundedRouting(){
        var b=new StagedMetrePatch.Bounds(0,0,4,3);
        var flat=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(10,10),"flat",b,12);
        check(MetreDebrisRouting.route(flat,new Point(0,1),new Point(3,1),1,1000).status()==MetreDebrisRouting.Status.SEARCH_EXHAUSTED_UNKNOWN,"step truncation is unknown");
        check(MetreDebrisRouting.route(flat,new Point(0,1),new Point(3,1),10,1).status()==MetreDebrisRouting.Status.SEARCH_EXHAUSTED_UNKNOWN,"edge truncation is unknown");
        check(MetreDebrisRouting.route(flat,new Point(0,1),new Point(3,1),10,1000).status()==MetreDebrisRouting.Status.FOUND,"level route is valid");
        var corner=StagedMetrePatch.sampleFinalDry((x,z)->{double h=x==0&&z==0?5:x==1&&z==1?0:10;return new StagedMetrePatch.DryColumn(h,h);},"blocked-corner",new StagedMetrePatch.Bounds(0,0,2,2),4);
        check(MetreDebrisRouting.route(corner,new Point(0,0),new Point(1,1),10,1000).status()==MetreDebrisRouting.Status.NO_ROUTE_IN_SUPPORT,"diagonal cannot tunnel through higher orthogonal columns");
    }
    private static void check(boolean condition,String message){assertions++;if(!condition)throw new AssertionError(message);}
    private static void rejects(Runnable action,String message){assertions++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){return;}throw new AssertionError(message);}
    private static void rejectsContaining(Runnable action,String detail){assertions++;try{action.run();}
        catch(IllegalArgumentException|IllegalStateException expected){if(expected.getMessage()!=null&&expected.getMessage().toLowerCase(java.util.Locale.ROOT).contains(detail.toLowerCase(java.util.Locale.ROOT)))return;throw new AssertionError("Expected rejection containing "+detail+", got "+expected,expected);}
        throw new AssertionError("Expected rejection containing "+detail);}
}
