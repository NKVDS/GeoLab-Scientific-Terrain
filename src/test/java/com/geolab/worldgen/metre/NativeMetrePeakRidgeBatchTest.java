package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.v3.CirqueMorphology;
import com.geolab.worldgen.v3.NearestLandformSearch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import static com.geolab.worldgen.metre.MetrePeakCrown.*;

/** All declared S01/S02/S04-S08/F06 basic forms exercised on synthetic frozen
 * metre parents. No game blocks, geological calibration or group acceptance. */
public final class NativeMetrePeakRidgeBatchTest {
    private static int assertions;
    private static final StagedMetrePatch.Bounds SUPPORT=new StagedMetrePatch.Bounds(-96,-96,193,193);
    private static final int COLUMNS=193*193;
    private static final StagedMetrePatch.Bounds CROWN=new StagedMetrePatch.Bounds(-40,-40,81,81);
    @FunctionalInterface private interface Heights {double at(int x,int z);}
    public static void main(String[] args){
        peakVariants();ridgeVariants();branchingAndCurve();approvalAndFinalMaterials();finalDryContext();rejections();
        System.out.println("NATIVE_METRE_PEAK_RIDGE_BATCH_OK assertions="+assertions
                +" scope=S01,S02,S04,S05,S06,S07,S08,F06 synthetic_parents=true actual_chunks=false");
    }
    private static StagedMetrePatch base(String id,Heights heights){return StagedMetrePatch.sampleFinalDry((x,z)->{
        double h=heights.at(x,z);return new StagedMetrePatch.DryColumn(h+10,h);
    },id,SUPPORT,COLUMNS);}
    private static void finalDryContext(){
        var reference=MetreRegionalEnvironment.Reference.scientific();
        var grid=new MetreRegionalEnvironment.Grid(-96,-96,5,5,48);
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int z=-96;z<=96;z+=48)for(int x=-96;x<=96;x+=48)
            controls.add(new MetreRegionalEnvironment.Control(reference.altitude(3200-2*Math.hypot(x,z)),
                    .7,.4,.2,.3,0,.8,18,.0065,1e-7,.2,0));
        var common=MetreRegionalEnvironment.freeze(41,"final-peak-test",reference,grid,controls,4096);
        var host=common.hostPatch(SUPPORT,COLUMNS);
        var result=peak(host,faces(host,4),List.of(cut("tracked-rounding",Kind.ROUNDING,0,0,8,8,1)));
        var dry=result.dry();
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(dry.stagedHostHeight(x,z),
                dry.stagedHeight(x,z)-(Math.abs(x)<=2&&Math.abs(z)<=2?12:0)),"later-cut",SUPPORT,COLUMNS);
        var descendant=MetreGenerationEvents.derive(dry,raw,MetreGenerationEvents.Stage.GEOMORPHIC_DRY,"later-cut");
        var rebound=result.withFinalDry(descendant);
        check(rebound.observationSupport().bounds().equals(result.observationSupport().bounds()),"final cut retains observation support");
        check(rebound.observationSupport().stagedHeight(0,0)==descendant.stagedHeight(0,0),"observations reread final cut");
        check(rebound.dry().lineage().orElseThrow().contains(MetreGenerationEvents.Stage.CROWN),"final context preserves crown ancestry");
        rejects(()->result.withFinalDry(host),"unrelated host is not a peak descendant");
        var wrong=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(dry.stagedHostHeight(x,z)+1,
                dry.stagedHeight(x,z)),"wrong-host",SUPPORT,COLUMNS).withLineage(descendant.lineage().orElseThrow());
        rejects(()->result.withFinalDry(wrong),"same lineage cannot replace frozen host");
    }
    private static List<MetreCirqueDryAdapter.Cut> faces(StagedMetrePatch base,int count){
        List<MetreCirqueDryAdapter.Cut> cuts=new ArrayList<>();
        for(int i=0;i<count;i++){double a=i*2*Math.PI/count;int x=(int)Math.round(64*Math.cos(a)),z=(int)Math.round(64*Math.sin(a));
            cuts.add(new MetreCirqueDryAdapter.Cut("face/"+i,x,z,base.stagedHeight(x,z),12,a+Math.PI,1,1,
                    CirqueMorphology.inherited(.7,.8,.6,.3,.4,.8,.1)));}
        return cuts;
    }
    private static Cut cut(String id,Kind kind,int x,int z,double length,double width,double depth){
        return new Cut(id,kind,new Point(x,z),0,length,width,depth,OptionalDouble.empty(),"synthetic-structure/"+id);
    }
    private static Proposal crown(StagedMetrePatch base,List<MetreCirqueDryAdapter.Cut> faces,List<Cut> cuts){
        return new Proposal("crown",base.witness().patchFingerprint(),CROWN,new Point(0,0),faces.stream().map(MetreCirqueDryAdapter.Cut::id).toList(),2700,cuts);
    }
    private static MetrePeakRidgeCompiler.Request request(StagedMetrePatch base,List<Proposal> crowns,
            List<MetreResidualRidgeNetwork.Node> nodes,List<MetreResidualRidgeNetwork.Edge> edges){
        return new MetrePeakRidgeCompiler.Request(base.witness().patchFingerprint(),"synthetic-frozen-ice-history",crowns,nodes,edges,
                MetrePeakRidgeObservation.Settings.teaching(COLUMNS,4_000_000),COLUMNS,10_000_000,64,64,5_000_000,50_000_000,1024);
    }
    private static MetrePeakRidgeCompiler.Result peak(StagedMetrePatch base,List<MetreCirqueDryAdapter.Cut> faces,List<Cut> cuts){
        return MetrePeakRidgeCompiler.compile(base,faces,request(base,List.of(crown(base,faces,cuts)),List.of(),List.of()));
    }
    private static Set<String> labels(MetrePeakRidgeCompiler.Result result){return result.observations().peaks().get(0).labels();}
    private static void peakVariants(){
        var tall=base("high-narrow",(x,z)->3200-2*Math.hypot(x,z));var parents=faces(tall,4);
        var symmetric=peak(tall,parents,List.of());
        has(labels(symmetric),"horn","horn_symmetric","residual_polyhedral_peak","tall_narrow_peak");
        check(symmetric.observations().peaks().get(0).effectiveCirqueFaces()==4,"all four surviving real faces counted");
        var stocky=base("low-stocky",(x,z)->3000-.5*Math.hypot(x,z));
        has(labels(peak(stocky,faces(stocky,4),List.of())),"horn","low_stocky_peak");
        var asymmetric=base("unequal-sides",(x,z)->3200-Math.hypot(x*(x<0?2:.6),z*1.5));
        has(labels(peak(asymmetric,faces(asymmetric,4),List.of())),"horn_asymmetric");
        var blunt=base("blunt",(x,z)->3000-.2*Math.hypot(x,z));var bluntResult=peak(blunt,faces(blunt,4),List.of());
        has(labels(bluntResult),"blunt_peak");check(!labels(bluntResult).contains("geolab:horn"),"gentle closed peak does not satisfy horn geometry");
        var residual=peak(tall,parents,List.of(cut("rounding",Kind.ROUNDING,0,0,20,20,12)));
        has(labels(residual),"residual_peak");
        var truncate=new Cut("truncate",Kind.TRUNCATION,new Point(0,0),0,40,40,80,OptionalDouble.of(3170),"synthetic-truncation-history");
        var truncated=peak(tall,parents,List.of(truncate));has(labels(truncated),"truncated_peak","blunt_peak");
        check(!labels(truncated).contains("geolab:horn"),"broad truncated platform is not forced into horn");
        var breached=peak(tall,parents,List.of(cut("breach",Kind.BREACH,0,0,36,12,120)));
        has(labels(breached),"breached_peak");
        var blocks=base("angular-block-top",(x,z)->3200-2*Math.max(Math.max(0,Math.abs(x)-3),Math.max(0,Math.abs(z)-3)));
        has(labels(peak(blocks,faces(blocks,4),List.of(cut("block-face",Kind.BLOCK_FACE,12,0,10,8,3)))),"blocky_peak");
        var doubleBase=base("two-crown-summits",(x,z)->Math.max(3200-2*Math.hypot(x+14,z),3195-2*Math.hypot(x-14,z)));
        var doubleResult=peak(doubleBase,faces(doubleBase,4),List.of());has(labels(doubleResult),"double_peak","toothed_peak");
        var tops=doubleResult.observations().peaks().get(0).crownSummits();
        check(tops.size()==2&&tops.get(0).solidTopY()>tops.get(1).solidTopY(),"measured primary/secondary relationship has two unequal actual tops");
        var many=base("variable-teeth",(x,z)->Math.max(3200-2*Math.hypot(x+20,z),Math.max(3197-2*Math.hypot(x-8,z-16),3193-2*Math.hypot(x-20,z+15))));
        var manyResult=peak(many,faces(many,4),List.of());has(labels(manyResult),"toothed_peak");
        check(manyResult.observations().peaks().get(0).crownSummits().size()>=3,"tooth count is not hardcoded to two");
        var oneSide=peak(tall,List.of(parents.get(0),parents.get(1)),List.of());
        check(!labels(oneSide).contains("geolab:horn"),"two parent IDs cannot invent multisided enclosure");
        // Frozen callback is not consulted again and source credits are one composed union.
        var overlap=List.of(cut("a",Kind.ROUNDING,0,0,20,20,10),cut("b",Kind.CROWN_NOTCH,0,0,18,15,12));
        var union=peak(tall,parents,overlap);long removal=union.crowns().removals().stream().mapToLong(MetrePeakCrown.Removal::addedSolidCubicMetres).sum();
        check(removal==union.dry().witness().removedCubicMetres()-tall.witness().removedCubicMetres(),"overlapping crown cuts measure union once");
        var reverse=new ArrayList<>(overlap);Collections.reverse(reverse);var reverseFaces=new ArrayList<>(parents);Collections.reverse(reverseFaces);
        check(peak(tall,reverseFaces,reverse).dry().witness().equals(union.dry().witness()),"process and face input order do not alter final identity");
        for(int z=-96;z<=96;z++)for(int x=-96;x<=96;x++){
            check(union.dry().stagedHeight(x,z)<=tall.stagedHeight(x,z),"no added horn or ridge wall");
            check(union.dry().stagedHostHeight(x,z)==tall.stagedHostHeight(x,z),"original pre-erosion host retained");
        }
    }
    private static List<MetreResidualRidgeNetwork.Station> stations(double width,double left,double right,double depth){
        return List.of(new MetreResidualRidgeNetwork.Station(0,width,18,left,right,0),
                new MetreResidualRidgeNetwork.Station(.2,width,18,left,right,depth),
                new MetreResidualRidgeNetwork.Station(.8,width,18,left,right,depth),
                new MetreResidualRidgeNetwork.Station(1,width,18,left,right,0));
    }
    private static MetreResidualRidgeNetwork.Notch notch(String id,Kind kind,double fraction,double depth,double width){
        return new MetreResidualRidgeNetwork.Notch(id,kind==Kind.BREACH?MetreResidualRidgeNetwork.Cause.FRACTURE_COLLAPSE:MetreResidualRidgeNetwork.Cause.OPPOSED_EROSION,
                kind,fraction,5,width,depth,2700,"synthetic-crest-process/"+id);
    }
    private static MetrePeakRidgeCompiler.Result ridge(StagedMetrePatch base,double width,double left,double right,double depth,
            double minimum,List<MetreResidualRidgeNetwork.Notch> notches){
        var nodes=List.of(new MetreResidualRidgeNetwork.Node("left",new Point(-75,0),0),new MetreResidualRidgeNetwork.Node("right",new Point(75,0),0));
        var edge=new MetreResidualRidgeNetwork.Edge("crest","left","right",new StagedMetrePatch.Bounds(-80,-28,161,57),minimum,stations(width,left,right,depth),notches,"synthetic-opposed-native-cirques");
        return MetrePeakRidgeCompiler.compile(base,List.of(),request(base,List.of(),nodes,List.of(edge)));
    }
    private static Set<String> ridgeLabels(MetrePeakRidgeCompiler.Result result){return result.observations().ridges().get(0).labels();}
    private static void ridgeVariants(){
        var bed=base("broad-crest-host",(x,z)->3200-.02*Math.abs(x)-2*Math.max(0,Math.abs(z)-6));
        var narrow=ridge(bed,1,2,2,20,3100,List.of());has(ridgeLabels(narrow),"ridge","narrow_ridge","two_sided_ridge");
        var wide=ridge(bed,6,2,2,8,3100,List.of());has(ridgeLabels(wide),"wide_ridge");
        check(wide.observations().ridges().get(0).connected(),"smooth broad residual remains connected");
        var one=base("one-steep-side",(x,z)->3200-.02*Math.abs(x)-(z>0?.2:2)*Math.abs(z));
        has(ridgeLabels(ridge(one,1,0,2,8,3100,List.of())),"one_sided_ridge");
        var sharp=base("sharp-crest-host",(x,z)->3200-.02*Math.abs(x)-4*Math.abs(z));
        var narrowCol=ridge(sharp,1,4,4,0,3100,List.of(notch("small-col",Kind.CROWN_NOTCH,.48,8,12)));
        has(ridgeLabels(narrowCol),"narrow_pass");
        var wideCol=ridge(bed,6,2,2,0,3100,List.of(notch("wide-col",Kind.CROWN_NOTCH,.48,8,12)));
        has(ridgeLabels(wideCol),"wide_col");
        var chain=ridge(sharp,1,4,4,0,3100,List.of(notch("a",Kind.CROWN_NOTCH,.22,10,12),notch("b",Kind.BLOCK_FACE,.49,10,12),notch("c",Kind.ROUNDING,.77,10,12)));
        has(ridgeLabels(chain),"saddle_chain","blocky_ridge","blunted_ridge","toothed_ridge");
        check(chain.observations().ridges().get(0).saddles().size()>=3,"variable nonuniform saddle series is measured");
        var singleTooth=base("one-top-between-two-saddles",(x,z)->3200+10*Math.exp(-x*x/80.)-.02*Math.abs(x)-4*Math.abs(z));
        var oneTooth=ridge(singleTooth,1,4,4,0,3100,List.of(notch("left-low",Kind.CROWN_NOTCH,.35,10,12),notch("right-low",Kind.CROWN_NOTCH,.65,10,12)));
        check(!ridgeLabels(oneTooth).contains("geolab:toothed_ridge"),"same tooth is not counted twice by short and saddle-pair observations");
        var broken=ridge(sharp,1,4,4,0,3160,List.of(notch("deep-breach",Kind.BREACH,.5,100,24)));
        has(ridgeLabels(broken),"broken_ridge","ridge_breach");
        check(!broken.observations().ridges().get(0).connected(),"full high corridor interruption is observed");
        var bypass=ridge(bed,6,2,2,0,3100,List.of(notch("shallow-interruption",Kind.BREACH,.5,12,2)));
        check(bypass.observations().ridges().get(0).connected()&&!ridgeLabels(bypass).contains("geolab:broken_ridge"),"alternate surviving high rock prevents false whole-ridge break");
        var endpoints=wide.ridges().nodes();
        for(var node:endpoints.values())check(wide.dry().stagedHeight(node.point().x(),node.point().z())==bed.stagedHeight(node.point().x(),node.point().z()),"complete graph ports retain actual heights");
    }
    private static void branchingAndCurve(){
        var curved=base("curved-inherited-crest",(x,z)->3200-.04*Math.abs(x)-3*Math.abs(z-10*Math.sin(x/18.)));
        var nodes=List.of(new MetreResidualRidgeNetwork.Node("up",new Point(-75,(int)Math.round(10*Math.sin(-75/18.))),0),
                new MetreResidualRidgeNetwork.Node("down",new Point(75,(int)Math.round(10*Math.sin(75/18.))),0));
        var edge=new MetreResidualRidgeNetwork.Edge("curved","up","down",new StagedMetrePatch.Bounds(-80,-30,161,61),3180,stations(1,3,3,8),List.of(),"synthetic-curved-host");
        var result=MetrePeakRidgeCompiler.compile(curved,List.of(),request(curved,List.of(),nodes,List.of(edge)));
        check(result.ridges().crests().get(0).points().stream().map(Point::z).distinct().count()>10,"route bends with actual inherited high ground");
        var flat=base("cirque-encircling-host",(x,z)->3200);
        var bowl=new MetreCirqueDryAdapter.Cut("native-low-bowl",0,0,3000,20,Math.PI/2,1,12,
                CirqueMorphology.inherited(.7,.8,.6,.3,.4,.8,.1));
        var eroded=MetreCirqueDryAdapter.onFrozenSubstrate(flat,"synthetic-native-ice-history",List.of(bowl)).stage(COLUMNS);
        var aroundNodes=List.of(new MetreResidualRidgeNetwork.Node("a",new Point(-65,0),0),new MetreResidualRidgeNetwork.Node("b",new Point(65,0),0));
        var aroundEdge=new MetreResidualRidgeNetwork.Edge("around","a","b",new StagedMetrePatch.Bounds(-75,-65,151,131),3100,stations(1,2,2,0),List.of(),"same-native-low-bowl");
        var around=MetrePeakRidgeCompiler.compile(eroded,List.of(bowl),request(eroded,List.of(),aroundNodes,List.of(aroundEdge)));
        check(around.ridges().crests().get(0).points().stream().anyMatch(p->Math.abs(p.z())>10),"actual native cirque low ground bends the residual crest around its basin");
        check(around.observations().ridges().get(0).connected(),"cirque-encircling crest remains joined to both native host ports");
        List<Point> ends=List.of(new Point(65,20),new Point(-50,65),new Point(-60,-45));
        var branchHost=base("actual-shared-junction",(x,z)->{
            double highest=2800;for(var end:ends){double length=Math.hypot(end.x(),end.z()),t=Math.max(0,Math.min(1,((double)x*end.x()+(double)z*end.z())/(length*length)));
                double distance=Math.hypot(x-t*end.x(),z-t*end.z());highest=Math.max(highest,3200-.6*t*length-3*Math.max(0,distance-2));}return highest;
        });
        List<MetreResidualRidgeNetwork.Node> graphNodes=new ArrayList<>();graphNodes.add(new MetreResidualRidgeNetwork.Node("hub",new Point(0,0),0));
        List<MetreResidualRidgeNetwork.Edge> edges=new ArrayList<>();
        for(int i=0;i<ends.size();i++){
            graphNodes.add(new MetreResidualRidgeNetwork.Node("end/"+i,ends.get(i),0));
            edges.add(new MetreResidualRidgeNetwork.Edge("arm/"+i,"hub","end/"+i,new StagedMetrePatch.Bounds(-80,-70,161,151),3100,stations(1,3,3,8),List.of(),"synthetic-shared-rock-junction"));
        }
        var branch=MetrePeakRidgeCompiler.compile(branchHost,List.of(),request(branchHost,List.of(),graphNodes,edges));
        check(branch.observations().branches().size()==1&&branch.observations().branches().get(0).survivingArms().size()==3,"three distinct surviving directions form real branch observation");
        var reverseNodes=new ArrayList<>(graphNodes);var reverseEdges=new ArrayList<>(edges);Collections.reverse(reverseNodes);Collections.reverse(reverseEdges);
        check(MetrePeakRidgeCompiler.compile(branchHost,List.of(),request(branchHost,List.of(),reverseNodes,reverseEdges)).dry().witness().equals(branch.dry().witness()),"graph input order stable");
    }
    private static void approvalAndFinalMaterials(){
        var host=base("approved-horn-host",(x,z)->3200-2*Math.hypot(x,z));var result=peak(host,faces(host,4),List.of(cut("flank",Kind.FLANK,15,0,15,20,8)));
        var material=SpatialMetreMaterialLedger.forPatch(result.dry(),List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","native-rock",COLUMNS,COLUMNS)),List.of());
        List<SpatialMetrePlanCompiler.Slot> slots=new ArrayList<>();List<SpatialMetrePlanCompiler.Geometry> candidates=new ArrayList<>();
        for(int i=0;i<5;i++){
            var b=new StagedMetrePatch.Bounds(-96+i*193,-96,193,193);String id="slot/"+i;slots.add(new SpatialMetrePlanCompiler.Slot(id,b));
            if(i==0){candidates.add(result.candidate(id,"native-peak-ridge",material,null));continue;}
            final int index=i;
            var dry=StagedMetrePatch.sampleFinalDry((x,z)->{double y=2000+(index==1?.1*(x-b.minX()):0);return new StagedMetrePatch.DryColumn(y,y);},"control/"+i,b,COLUMNS);
            candidates.add(new SpatialMetrePlanCompiler.Geometry(id,"control/"+i,dry,null,SpatialMetreMaterialLedger.forPatch(dry,
                    List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","control-rock/"+i,COLUMNS,COLUMNS)),List.of())));
        }
        var domain=new SpatialMetrePlanCompiler.Parent("domain",new StagedMetrePatch.Bounds(-96,-96,193*5,193),"synthetic-closed-domain","synthetic-dry",slots);
        var frozen=SpatialMetrePlanCompiler.freeze(707,-2048,6144,10000,"native-peak-ridge-deps",new SpatialMetrePlanCompiler.Criteria(8,1),List.of(domain),new MetreErosionInventory(List.of(result.erosionSource("composed-source"))));
        var compilation=frozen.compile(candidates);check(compilation.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"native crown/crest reaches existing complete spatial approval");
        var settings=new ApprovedMetreCatalogue.Settings(4,COLUMNS*5,32);
        var generic=ApprovedMetreCatalogue.bind(compilation.world(),compilation.contract(),compilation.provider(),compilation.bindings(),settings);
        rejects(()->generic.requireSearchLabel("geolab:horn"),"generic summit directory cannot claim horn absence");
        var catalogue=ApprovedMetreCatalogue.bind(compilation.world(),compilation.contract(),compilation.provider(),compilation.bindings(),settings,List.of(result));
        check(catalogue.observations().stream().anyMatch(o->o.target().labels().contains("geolab:horn")),"native final process observations enter approved directory");
        var query=new NearestLandformSearch.Query(.5,.5,60,"geolab:horn",1000);
        check(catalogue.search(query,()->false).status()==NearestLandformSearch.Status.FOUND,"registered native horn can be located");
        check(catalogue.defaultRadius(220,0,8192,"geolab:horn")==0,"native label radius excludes unsurveyed control slots");
        rejects(()->ApprovedMetreCatalogue.bind(compilation.world(),compilation.contract(),compilation.provider(),compilation.bindings(),settings,List.of(result,result)),"duplicate native context");
        var other=peak(host,faces(host,4),List.of());
        rejects(()->ApprovedMetreCatalogue.bind(compilation.world(),compilation.contract(),compilation.provider(),compilation.bindings(),settings,List.of(other)),"unselected native geometry context");
        rejects(()->catalogue.search(new NearestLandformSearch.Query(220,0,20,"geolab:horn",1000),()->false),"unsurveyed control slots do not certify horn absence");
        // Fill a two-tooth crown with an explicitly funded flat layer; old tooth label must disappear.
        var two=base("filled-crown-host",(x,z)->Math.max(3200-2*Math.hypot(x+14,z),3195-2*Math.hypot(x-14,z)));
        var doubleResult=peak(two,faces(two,4),List.of());has(labels(doubleResult),"toothed_peak");
        var donor=new MetreErosionInventory.Source("synthetic-measured-supply",StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(4300,3300),"independent-donor",new StagedMetrePatch.Bounds(200,0,20,20),400));
        var deposit=SpatialMetreMaterialLedger.sampleDeposit(doubleResult.dry(),"crown-burial",donor.resource(),SpatialMetreMaterialLedger.DepositMaterial.COARSE_DIRT,0,
                (x,z)->Math.abs(x)<=35&&Math.abs(z)<=30?Math.max(doubleResult.dry().stagedHeight(x,z),3200):doubleResult.dry().stagedHeight(x,z),COLUMNS);
        check(deposit.solidCubicMetres()<=donor.solidCubicMetres(),"burial test uses actual independent measured volume");
        var filled=SpatialMetreMaterialLedger.forPatch(doubleResult.dry(),List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","native-rock",COLUMNS,COLUMNS)),List.of(deposit));
        check(!doubleResult.observeMaterials(filled).peaks().get(0).labels().contains("geolab:toothed_peak"),"funded final cover hides old teeth before observation");
        compilation.provider().publishFailure(compilation.world(),compilation.contract(),
                new ExhibitSelection.Result(ExhibitSelection.Status.INFEASIBLE_FOR_POOL,java.util.Map.of(),null,0,"synthetic revocation"),"synthetic revocation");
        rejects(()->catalogue.observations(),"native peak/ridge directory stops on approval revocation");
    }
    private static void rejections(){
        var host=base("negative-tests",(x,z)->3200-2*Math.hypot(x,z));var faces=faces(host,4);var p=crown(host,faces,List.of());
        rejects(()->MetrePeakCrown.compose(host,List.of(new Proposal("wrong","stale",CROWN,p.anchor(),p.cirqueIds(),2700,List.of())),COLUMNS,100000),"stale crown parent");
        rejects(()->peak(host,faces,List.of(cut("too-wide",Kind.FLANK,0,0,60,60,10))),"no truncated source footprint");
        rejects(()->MetrePeakRidgeCompiler.compile(host,List.of(),request(host,List.of(p),List.of(),List.of())),"no fake native face identity");
        var staleMaterials=SpatialMetreMaterialLedger.forPatch(host,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","old",COLUMNS,COLUMNS)),List.of());
        var result=peak(host,faces,List.of());rejects(()->result.candidate("s","a",staleMaterials,null),"materials require final context identity");
        var request=request(host,List.of(p),List.of(),List.of());
        var tiny=new MetrePeakRidgeCompiler.Request(request.parentDryFingerprint(),request.cirqueHistoryEvidence(),request.crowns(),request.nodes(),request.edges(),
                MetrePeakRidgeObservation.Settings.teaching(COLUMNS,1),COLUMNS,100000,64,64,100000,100000,1000);
        rejectsContaining(()->MetrePeakRidgeCompiler.compile(host,faces,tiny),"SEARCH_EXHAUSTED_UNKNOWN");
        var ridgeBase=base("disconnected-high-ground",(x,z)->x<-10||x>10?3200:2800);
        rejectsContaining(()->ridge(ridgeBase,1,2,2,0,3100,List.of()),"NO_CREST_IN_SUPPORT");
        var nodes=List.of(new MetreResidualRidgeNetwork.Node("a",new Point(-75,0),0),new MetreResidualRidgeNetwork.Node("b",new Point(75,0),0));
        var bed=base("budget-host",(x,z)->3200-2*Math.abs(z));var edge=new MetreResidualRidgeNetwork.Edge("e","a","b",new StagedMetrePatch.Bounds(-80,-20,161,41),3100,stations(1,2,2,0),List.of(),"evidence");
        rejectsContaining(()->MetreResidualRidgeNetwork.compile(bed,new MetreResidualRidgeNetwork.Request(bed.witness().patchFingerprint(),nodes,List.of(edge),COLUMNS,64,64,1,10000000,1000)),"SEARCH_EXHAUSTED_UNKNOWN");
        rejectsContaining(()->MetreResidualRidgeNetwork.compile(bed,new MetreResidualRidgeNetwork.Request(bed.witness().patchFingerprint(),nodes,List.of(edge),COLUMNS,64,64,1000000,1,1000)),"SEARCH_EXHAUSTED_UNKNOWN");
        var portCut=new MetreResidualRidgeNetwork.Edge("e","a","b",edge.corridor(),3100,stations(1,2,2,0),List.of(notch("port-cut",Kind.BREACH,.01,20,20)),"evidence");
        rejects(()->MetreResidualRidgeNetwork.compile(bed,new MetreResidualRidgeNetwork.Request(bed.witness().patchFingerprint(),nodes,List.of(portCut),COLUMNS,64,64,1000000,10000000,1000)),"shared crest ports cannot be cut away");
    }
    private static void has(Set<String> labels,String... expected){for(String label:expected)check(labels.contains("geolab:"+label),"Expected "+label+", actual "+labels);}
    private static void check(boolean c,String message){assertions++;if(!c)throw new AssertionError(message);}
    private static void rejects(Runnable action,String message){assertions++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){return;}throw new AssertionError(message);}
    private static void rejectsContaining(Runnable action,String message){assertions++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){if(expected.getMessage().contains(message))return;throw new AssertionError("Expected "+message+", got "+expected,expected);}throw new AssertionError(message);}
}
