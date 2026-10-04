package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.v3.CirqueMorphology;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import static com.geolab.worldgen.metre.MetreGenerationEvents.Stage;

/** Shared-datum fields -> existing V4 operators -> actual finite approval and
 * final directory. Synthetic numeric regional inputs, not a game-world claim. */
public final class NativeMetreRegionalEnvironmentTest {
    private static int assertions;
    private static final int COLUMNS=129*129;
    private static final StagedMetrePatch.Bounds CORE=new StagedMetrePatch.Bounds(-64,-64,129,129);
    private static MetreRegionalEnvironment.Control control(double y,double ice,double temperature){
        return new MetreRegionalEnvironment.Control(MetreRegionalEnvironment.Reference.scientific().altitude(y),.7,.4,.3,.2,.1,ice,temperature,.0065,1e-7,.3,2.8);
    }
    private static MetreRegionalEnvironment environment(String id,MetreRegionalEnvironment.Grid grid,java.util.function.IntBinaryOperator y,int events){
        var c=new ArrayList<MetreRegionalEnvironment.Control>();for(int z=0;z<grid.depth();z++)for(int x=0;x<grid.width();x++)c.add(control(y.applyAsInt(grid.minX()+x*grid.stepMetres(),grid.minZ()+z*grid.stepMetres()),.8,20));
        return MetreRegionalEnvironment.freeze(87,id,MetreRegionalEnvironment.Reference.scientific(),grid,c,events);
    }
    public static void main(String[] args)throws Exception {
        roundedAndAngularSeams();referenceAndSeams();catchmentsAndMountain();waterAndRejections();
        var common=environment("coherent-regional-fields",new MetreRegionalEnvironment.Grid(-96,-96,25,7,32),(x,z)->
                x<=128?3200-Math.abs(x)/10-2*Math.abs(z):2000,512);
        var peaks=peakRidgeChain(common);var debris=debris(common,peaks.dry());
        var tree=approval(common,debris);
        Files.createDirectories(Path.of("build/metre-environment"));
        var lines=new ArrayList<String>();lines.add("environment="+common.fingerprint());lines.add("elevation="+common.elevations());
        for(var n:tree.nodes())lines.add(n.stage()+" "+n.id()+" parents="+n.parents()+" artifact="+n.artifactFingerprint());
        Files.write(Path.of("build/metre-environment/event-tree.txt"),lines);
        System.out.println("NATIVE_METRE_REGIONAL_ENVIRONMENT_OK assertions="+assertions+" nodes="+tree.nodes().size()+" synthetic_region=true actual_chunks=false");
    }
    private static MetreRegionalEnvironment.Control seamControl(double resistance,double direction){
        return new MetreRegionalEnvironment.Control(1000,resistance,.4,direction,.2,.1,.8,20,.0065,1e-7,.3,direction);
    }
    private static void roundedAndAngularSeams(){
        var ref=MetreRegionalEnvironment.Reference.scientific();
        var left=MetreRegionalEnvironment.freeze(87,"rounded-left",ref,new MetreRegionalEnvironment.Grid(0,0,2,2,32),
                List.of(seamControl(.9,.3),seamControl(.1,.3),seamControl(.9,.3),seamControl(.1,.3)),128);
        var right=MetreRegionalEnvironment.freeze(87,"rounded-right",ref,new MetreRegionalEnvironment.Grid(32,0,2,2,32),
                List.of(seamControl(.1,.3),seamControl(.2,.3),seamControl(.1,.3),seamControl(.2,.3)),128);
        check(left.sample(32,0).rockResistance()!=right.sample(32,0).rockResistance(),"fixture reproduces interpolation roundoff");
        left.requireSharedEdge(right,33);check(true,"matching supplied controls tolerate roundoff");
        var mismatch=MetreRegionalEnvironment.freeze(87,"bad-resistance",ref,right.grid(),java.util.Collections.nCopies(4,seamControl(.101,.3)),128);
        rejects(()->left.requireSharedEdge(mismatch,33),"true scalar seam mismatch still rejects");
        var west=MetreRegionalEnvironment.freeze(87,"angle-left",ref,left.grid(),java.util.Collections.nCopies(4,seamControl(.1,Math.PI-1e-12)),128);
        var east=MetreRegionalEnvironment.freeze(87,"angle-right",ref,right.grid(),java.util.Collections.nCopies(4,seamControl(.1,-Math.PI+1e-12)),128);
        west.requireSharedEdge(east,33);check(true,"equivalent wrapped directions tolerate roundoff");
        var wrongAngle=MetreRegionalEnvironment.freeze(87,"wrong-angle",ref,right.grid(),java.util.Collections.nCopies(4,seamControl(.1,Math.PI-.001)),128);
        rejects(()->west.requireSharedEdge(wrongAngle,33),"real angular mismatch still rejects");
        var wrongWind=new MetreRegionalEnvironment.Control(1000,.1,.4,.3,.2,.1,.8,20,.0065,1e-7,.3,.301);
        var windy=MetreRegionalEnvironment.freeze(87,"wrong-wind-only",ref,right.grid(),java.util.Collections.nCopies(4,wrongWind),128);
        rejects(()->left.requireSharedEdge(windy,33),"wind is compared independently of joint strike");
        var wrongRain=new MetreRegionalEnvironment.Control(1000,.1,.4,.3,.2,.1,.8,20,.0065,1.001e-7,.3,.3);
        var rainy=MetreRegionalEnvironment.freeze(87,"wrong-rain-only",ref,right.grid(),java.util.Collections.nCopies(4,wrongRain),128);
        rejects(()->left.requireSharedEdge(rainy,33),"small precipitation magnitudes retain their own tolerance");
    }
    private static void referenceAndSeams(){
        var ref=MetreRegionalEnvironment.Reference.scientific();check(ref.world().minY()==-2048&&ref.world().maxYExclusive()==6144&&ref.seaLevelY()==-1024,"one common 8192 envelope and sea datum");
        check(ref.worldY(1200)==176&&ref.altitude(-120)==904,"one metre per block with negative altitudes");
        var common=environment("high-to-low",new MetreRegionalEnvironment.Grid(0,0,3,2,100),(x,z)->x==0?3200:x==100?1400:-824,512);
        check(common.elevations().minimumHostY()==-824&&common.elevations().maximumHostY()==3200,"host has one genuine regional elevation range");
        check(common.height(50,50)==2300&&common.height(150,50)==288,"continuous high massif to low basin transition");
        check(common.height(200,50)==-824&&!ref.valleySearch().contains(ref.altitude(common.height(200,50))),"search band never clips or raises lowland host");
        var survey=common.survey(ref.valleySearch(),new StagedMetrePatch.Bounds(0,50,201,1),201);
        check(survey.surveyedColumns()==201&&survey.eligible().stream().allMatch(p->ref.valleySearch().contains(ref.altitude(p.groundY()))),"common search surveys actual elevations without inventing landforms");
        check(common.sample(0,0).temperatureC()<common.sample(200,0).temperatureC()&&common.sample(0,0).ancientIce()==common.sample(200,0).ancientIce(),"modern altitude climate and ancient history are separate");
        var patch=common.hostPatch(new StagedMetrePatch.Bounds(0,0,201,101),20301);
        check(patch.witness().minSurface()==-824&&patch.lineage().isPresent(),"actual frozen host retains low ground and shared identity");
        var right=environment("adjacent-lowland",new MetreRegionalEnvironment.Grid(200,0,2,2,100),(x,z)->-824,512);
        common.requireSharedEdge(right,101);check(true,"actual field seam agrees at every metre");
        var bad=environment("bad-edge",right.grid(),(x,z)->-823,512);
        rejects(()->common.requireSharedEdge(bad,101),"height seam mismatch");
        rejects(()->common.requireSharedEdge(right,10),"bounded complete seam survey");
        rejects(()->common.survey(ref.valleySearch(),patch.bounds(),1),"elevation search budget is unknown, never partial eligibility");
        var mutable=new ArrayList<>(List.of(control(100,.8,20),control(100,.8,20),control(100,.8,20),control(100,.8,20)));
        var frozen=MetreRegionalEnvironment.freeze(87,"immutable-fields",ref,new MetreRegionalEnvironment.Grid(0,0,2,2,10),mutable,512);
        mutable.set(0,control(3000,0,-20));check(frozen.height(0,0)==100&&frozen.sample(0,0).ancientIce()==.8,"external control mutation cannot change frozen shared fields");
    }
    private static void catchmentsAndMountain(){
        var common=environment("regional-valley-parent",new MetreRegionalEnvironment.Grid(-32,-32,3,3,32),(x,z)->1800+2*x,512);
        var grid=new MetreCatchmentCompiler.Grid(-24,-24,49,49,1);
        int out=24*49;var parent=new MetreCatchmentCompiler.Parent("common-basin",common.fingerprint(),grid,out,"real-edge",1730,common.valleySettings());
        var compiled=MetreCatchmentCompiler.compile(parent,common,new MetreCatchmentCompiler.Settings(50,.01,4,3000,3000));
        var bounds=new StagedMetrePatch.Bounds(-24,-24,49,49);var dry=compiled.stage(bounds,3000);
        check(dry.lineage().orElseThrow().contains(Stage.CATCHMENT)&&dry.lineage().orElseThrow().contains(Stage.VALLEY),"actual catchment and valley events consume common host and conditions");
        var reach=compiled.network().reaches().keySet().stream().min(java.util.Comparator.comparingDouble(id->{var p=compiled.network().frame(id,.5).position();return Math.hypot(p.x(),p.z());})).orElseThrow();
        var frame=compiled.network().frame(reach,.5);
        double offset=frame.position().x()<-20&&frame.tangentZ()!=0?-2*Math.signum(frame.tangentZ()):2;
        var p=new MetreCirquePlacement.Proposal("regional-side-cirque",compiled.evidence().fingerprint(),common.ancientIceEvidence(),reach,
                MetreCirquePlacement.Location.VALLEY_SIDE,.5,offset,0,5,0,3,1,2,CirqueMorphology.neutral());
        var mountain=MetreMountainDryCompiler.compile(compiled,new MetreMountainDryCompiler.Request(bounds,Map.of(),Map.of(),List.of(p),3000,4,10000));
        check(mountain.dry().lineage().orElseThrow().contains(Stage.CIRQUES),"previous mountain composition retains common ancient-ice root");
        check(mountain.dry().stagedHostHeight(0,0)==common.height(0,0),"cirque inherits actual regional host altitude");
        var stale=new MetreCirquePlacement.Proposal(p.id(),p.parentEvidence(),"independent-ice-history",p.receivingReach(),p.location(),p.alongFraction(),p.lateralOffsetMetres(),p.headSetbackMetres(),p.floorDropMetres(),p.minimumHighClearanceMetres(),p.radiusMetres(),p.ellipticity(),p.slope(),p.shape());
        rejects(()->MetreMountainDryCompiler.compile(compiled,new MetreMountainDryCompiler.Request(bounds,Map.of(),Map.of(),List.of(stale),3000,4,10000)),"independent ice event cannot replace shared parent");
        // Exact closed mask with its observed external halo, all supplied by this environment.
        var g=new MetreRegionalEnvironment.Grid(-9,-9,19,19,1);
        var maskEnv=environment("exact-mask-field",g,(x,z)->{
            int r=Math.max(Math.abs(x),Math.abs(z));int y=r<=3?100+8*x*x+4*(z+3):500-10*(Math.abs(x)+Math.abs(z));
            if(x==0&&z>=-6&&z<=-3)y=100+5*(z+3);return y;
        },512);
        var found=MetreCatchmentDiscovery.discoverTopographic(new MetreCatchmentDiscovery.Search(-7,-7,15,15),maskEnv.topographicHost(),new MetreCatchmentDiscovery.TopographicSettings(289,100000,3));
        var masked=MetreCatchmentCompiler.compile(new MetreCatchmentCompiler.MaskedParent("shared-mask",maskEnv.fingerprint(),found,"mask-out",new MetreValleyNetwork.Settings(-1500,4000,.02,.5,3000,100000)),maskEnv,
                new MetreCatchmentCompiler.Settings(3,.01,2,289,289));
        check(masked.commonEnvironment().orElseThrow()==maskEnv&&masked.boundary().size()>0,"actual irregular mask and external port inherit shared fields");
    }
    private static MetrePeakRidgeCompiler.Result peakRidgeChain(MetreRegionalEnvironment common){
        var host=common.hostPatch(CORE,COLUMNS);var cuts=new ArrayList<MetreCirqueDryAdapter.Cut>();
        for(int z:new int[]{-45,45})cuts.add(new MetreCirqueDryAdapter.Cut("regional-cirque/"+z,0,z,common.height(0,z)-15,6,z<0?Math.PI/2:-Math.PI/2,1,10,CirqueMorphology.neutral()));
        var cirques=MetreCirqueDryAdapter.onFrozenSubstrate(host,common.ancientIceEvidence(),cuts).stage(COLUMNS);
        var crown=new MetrePeakCrown.Proposal("regional-crown",cirques.witness().patchFingerprint(),new StagedMetrePatch.Bounds(-30,-30,61,61),new MetrePeakCrown.Point(0,0),cuts.stream().map(MetreCirqueDryAdapter.Cut::id).toList(),2700,
                List.of(new MetrePeakCrown.Cut("joint-face",MetrePeakCrown.Kind.FLANK,new MetrePeakCrown.Point(10,15),.3,8,6,2,OptionalDouble.empty(),common.fingerprint())));
        var nodes=List.of(new MetreResidualRidgeNetwork.Node("west",new MetrePeakCrown.Point(-40,0),0),new MetreResidualRidgeNetwork.Node("east",new MetrePeakCrown.Point(40,0),0));
        var stations=List.of(new MetreResidualRidgeNetwork.Station(0,1,8,2,2,0),new MetreResidualRidgeNetwork.Station(.5,1,8,2,2,4),new MetreResidualRidgeNetwork.Station(1,1,8,2,2,0));
        var edge=new MetreResidualRidgeNetwork.Edge("shared-crest","west","east",new StagedMetrePatch.Bounds(-45,-15,91,31),3100,stations,List.of(),common.fingerprint());
        var result=MetrePeakRidgeCompiler.compile(cirques,cuts,new MetrePeakRidgeCompiler.Request(cirques.witness().patchFingerprint(),common.ancientIceEvidence(),List.of(crown),nodes,List.of(edge),
                MetrePeakRidgeObservation.Settings.teaching(COLUMNS,1000000),COLUMNS,1000000,16,16,1000000,3000000,512));
        var tree=result.dry().lineage().orElseThrow();for(var stage:List.of(Stage.CIRQUES,Stage.CROWN,Stage.RIDGE,Stage.FINAL_DRY))check(tree.contains(stage),"existing peak/ridge operator is in executed graph: "+stage);
        for(int z=-64;z<=64;z++)for(int x=-64;x<=64;x++)check(result.dry().stagedHostHeight(x,z)==common.height(x,z),"same regional original host survives every local erosion stage");
        return result;
    }
    private static MetreDebrisBatchCompiler.Result debris(MetreRegionalEnvironment common,StagedMetrePatch base){
        var scar=new MetreDebrisGeometry.Footprint(new MetreDebrisGeometry.Point(-30,20),0,2,2,MetreDebrisGeometry.Shape.SOURCE_SCAR);
        var source=new MetreDebrisDetachment.Proposal("real-regional-scar",base.witness().patchFingerprint(),common.fingerprint(),scar,1,Optional.empty());
        var cone=new MetreDebrisGeometry.Footprint(new MetreDebrisGeometry.Point(-30,45),0,3,2,MetreDebrisGeometry.Shape.CONE);
        var body=new MetreDebrisBatchCompiler.Body("regional-cone",base.witness().patchFingerprint(),MetreDebrisGeometry.Shape.CONE,1,.2,SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,
                List.of(new MetreDebrisBatchCompiler.Feed(source.id(),cone)),Optional.empty(),0,4);
        var port=new MetreDebrisBatchCompiler.BoundaryPort("shared-outside-port",base.witness().patchFingerprint(),new MetreDebrisGeometry.Point(-30,64),new MetreDebrisGeometry.Point(-30,65),common.height(-30,65),common.fingerprint());
        var result=MetreDebrisBatchCompiler.compile(base,new MetreDebrisBatchCompiler.Request(List.of(source),List.of(body),List.of(new MetreDebrisBatchCompiler.ExportIntent(source.id(),port)),
                List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","regional-rock",COLUMNS,COLUMNS)),COLUMNS,8,8,100,100000,512,2000000));
        check(result.eventTree().orElseThrow().contains(Stage.TRANSPORT)&&result.eventTree().orElseThrow().contains(Stage.MATERIAL_SETTLEMENT),"actual routes and funded materials inherit executed regional graph");
        check(result.detachment().sources().get(0).measured().patch().lineage().isPresent(),"incremental stock retains shared identity without crediting old erosion");
        check(result.balances().values().stream().allMatch(b->b.unplacedSolid()==0),"regional material chain has no unplaced stock");return result;
    }
    private static MetreGenerationEvents.Lineage approval(MetreRegionalEnvironment common,MetreDebrisBatchCompiler.Result debris){
        var slots=new ArrayList<SpatialMetrePlanCompiler.Slot>();var candidates=new ArrayList<SpatialMetrePlanCompiler.Geometry>();
        for(int i=0;i<5;i++){
            var b=new StagedMetrePatch.Bounds(-64+i*129,-64,129,129);String id="regional-slot/"+i;slots.add(new SpatialMetrePlanCompiler.Slot(id,b));
            if(i==0)candidates.add(debris.candidate(id,"funded",null));
            else {var dry=common.hostPatch(b,COLUMNS);candidates.add(new SpatialMetrePlanCompiler.Geometry(id,"shared-host",dry,null,
                    SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","regional-rock/"+i,COLUMNS,COLUMNS)),List.of())));}
        }
        var parent=new SpatialMetrePlanCompiler.Parent("synthetic-closed-regional-domain",new StagedMetrePatch.Bounds(-64,-64,645,129),"explicit-finite-support-not-a-global-catchment","dry-no-water-claim",slots);
        var frozen=SpatialMetrePlanCompiler.freeze(common,10000,"regional-generation",new SpatialMetrePlanCompiler.Criteria(20,1),List.of(parent),debris.detachment().inventory());
        var result=frozen.compile(candidates);check(result.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"coherent host and prior V4 content reach existing 3:2 finite approval");
        var catalogue=ApprovedMetreCatalogue.bind(result.world(),result.contract(),result.provider(),result.bindings(),new ApprovedMetreCatalogue.Settings(4,COLUMNS*5,32));
        var selected=result.eventTree().orElseThrow();var tree=MetreGenerationEvents.publication(selected,catalogue.eventTree().orElseThrow(),result.provider().consume(result.world(),result.contract()).plan().orElseThrow().approvalFingerprint());
        check(tree.current().stage()==Stage.PUBLICATION&&tree.contains(Stage.OBSERVATION)&&tree.contains(Stage.CANDIDATE),"publication depends on actual selection and final observed columns");
        var by=new java.util.HashMap<String,MetreGenerationEvents.Node>();for(var n:tree.nodes()){for(String p:n.parents())check(by.containsKey(p),"executed graph is acyclic and ordered before each consumer");by.put(n.id(),n);}
        var reversed=new ArrayList<>(candidates);java.util.Collections.reverse(reversed);check(frozen.compile(reversed).eventTree().orElseThrow().fingerprint().equals(selected.fingerprint()),"candidate enumeration order does not perturb event identity");
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(2000,2000),"unrelated",slots.get(4).support(),COLUMNS);
        var bad=new ArrayList<>(candidates);bad.set(4,new SpatialMetrePlanCompiler.Geometry(slots.get(4).id(),"untracked",raw,null,SpatialMetreMaterialLedger.forPatch(raw,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","untracked-rock",COLUMNS,COLUMNS)),List.of())));
        rejects(()->frozen.compile(bad),"production common freeze rejects untracked candidate");
        result.provider().publishFailure(result.world(),result.contract(),new ExhibitSelection.Result(ExhibitSelection.Status.INFEASIBLE_FOR_POOL,Map.of(),null,0,"synthetic revoke"),"synthetic revoke");
        rejects(()->result.eventTree(),"event selection is unavailable after approval revocation");return tree;
    }
    private static void waterAndRejections(){
        var grid=new MetreRegionalEnvironment.Grid(0,0,9,9,1);
        var common=environment("shared-basin",grid,(x,z)->x>=2&&x<=6&&z>=2&&z<=6?3000:z==4&&x==8?3005:z==4&&x==7?3009:3012,512);
        var dry=common.hostPatch(new StagedMetrePatch.Bounds(0,0,9,9),81);
        var water=StagedMetreHydrology.compile(dry,new StagedMetreHydrology.Parent("bounded-basin",common.fingerprint(),dry.witness().patchFingerprint(),4,4,
                List.of(new StagedMetreHydrology.Outlet("escape",8,4,3005)),new StaticBasinSolver.WaterBudget(12,0,2990)),81);
        check(water.lineage().orElseThrow().contains(Stage.CURRENT_CLIMATE)&&water.lineage().orElseThrow().contains(Stage.WATER),"water uses shared current-climate identity without deriving fake discharge");
        check(water.witness().netRecharge()==12,"independent numeric water budget is preserved");
        rejects(()->environment("too-high",grid,(x,z)->4001,512),"natural envelope rejects rather than clips host");
        var below=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(3000,-1501),"over-cut",dry.bounds(),81);
        rejects(()->MetreGenerationEvents.derive(dry,below,Stage.CROWN,"over-cut"),"local erosion cannot leave natural envelope");
        var futureRaw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(dry.stagedHostHeight(x,z),dry.stagedHeight(x,z)),"future-process",dry.bounds(),81);
        var future=MetreGenerationEvents.derive(dry,futureRaw,Stage.GEOMORPHIC_DRY,"future-independent-process-evidence");
        check(future.lineage().orElseThrow().contains(Stage.GEOMORPHIC_DRY)&&future.stagedHostHeight(4,4)==common.height(4,4),"future dry entry inherits the same datum and immutable host");
        check(future.lineage().orElseThrow().random("shape",0)==future.lineage().orElseThrow().random("shape",0),"event-owned draw is deterministic");
        rejects(()->MetreGenerationEvents.derive(dry,futureRaw,Stage.WATER,"invalid-dry-stage"),"dry derivation cannot forge another event type");
        var replacedHost=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(3013,dry.stagedHeight(x,z)),"independent-host",dry.bounds(),81);
        rejects(()->MetreGenerationEvents.derive(dry,replacedHost,Stage.GEOMORPHIC_DRY,"replaced-host"),"future module cannot replace regional original host");
        var small=environment("event-budget",grid,(x,z)->3000,8).hostPatch(dry.bounds(),81);
        var unchanged=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(3000,3000),"unchanged",dry.bounds(),81);
        var first=MetreGenerationEvents.derive(small,unchanged,Stage.CROWN,"first");
        rejects(()->MetreGenerationEvents.derive(first,unchanged,Stage.RIDGE,"one-more"),"bounded event graph refuses truncation");
        rejects(()->MetreGenerationEvents.append(dry.lineage().orElseThrow(),Stage.CANDIDATE,"no-material"),"typed candidate dependency requires materials");
        var foreign=environment("other-region",grid,(x,z)->3000,512).hostPatch(dry.bounds(),81);
        rejects(()->MetreGenerationEvents.append(dry.lineage().orElseThrow(),Stage.FINAL_DRY,"mixed",foreign.lineage().orElseThrow()),"mixed regional lineage refused");
    }
    private static void check(boolean c,String message){assertions++;if(!c)throw new AssertionError(message);}
    private static void rejects(Runnable action,String message){assertions++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){return;}throw new AssertionError(message);}
}
