package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.v3.CirqueMorphology;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Synthetic native parents exercise S09-S11/S13-S16 paths; no Minecraft or group-completion claim. */
public final class NativeMetreMountainBatchTest {
    private static int assertions;
    public static void main(String[] args) {
        variableSections();
        placedCirques();
        frozenBatchAndCandidate();
        System.out.println("NATIVE_METRE_MOUNTAIN_BATCH_OK assertions=" + assertions
                + " scope=S09,S10,S11,S13,S14,S15,S16 synthetic_parents=true actual_chunks=false");
    }
    private static MetreValleySection section(String evidence) {
        var a = new MetreValleySection.Station(.45, 1.8, .25, 1.5,
                new MetreValleySection.Shoulder(20, 45, .1), MetreValleySection.Shoulder.none());
        var b = new MetreValleySection.Station(.55, 1.8, .25, 1.5,
                a.leftShoulder(), a.rightShoulder());
        return new MetreValleySection("section/variable", evidence, List.of(MetreValleySection.Station.neutral(0),
                MetreValleySection.Station.neutral(.2), a, b, MetreValleySection.Station.neutral(.8),
                MetreValleySection.Station.neutral(1)));
    }
    private static MetreValleyGrade grade(String evidence) {
        return new MetreValleyGrade("grade/steps", evidence, MetreValleyGrade.Kind.ROCK_BAR_STEPS,
                List.of(new MetreValleyGrade.Knot(0,0),new MetreValleyGrade.Knot(.2,.05),
                        new MetreValleyGrade.Knot(.35,.45),new MetreValleyGrade.Knot(.65,.50),
                        new MetreValleyGrade.Knot(.8,.95),new MetreValleyGrade.Knot(1,1)));
    }
    private static void variableSections() {
        var nodes = List.of(new MetreValleyNetwork.Node("up",new MetreValleyNetwork.Point(0,0),900,10000,.6,1,0),
                new MetreValleyNetwork.Node("out",new MetreValleyNetwork.Point(1000,0),800,10000,.6,1,0));
        var reaches = List.of(new MetreValleyNetwork.Reach("real-reach","up","out",
                List.of(nodes.get(0).position(),nodes.get(1).position())));
        var settings = new MetreValleyNetwork.Settings(0,1000,.2,5,4,100000);
        var base = new MetreValleyNetwork(nodes,reaches,settings,"host");
        var profile = section("parent");
        var shaped = base.withSections(Map.of("real-reach",profile));
        check(shaped.section("real-reach",0).equals(base.section("real-reach",0))
                && shaped.section("real-reach",1).equals(base.section("real-reach",1)),"complete port sections unchanged");
        check(shaped.section("real-reach",.5).floorHalfWidthMetres()
                == 1.8 * base.section("real-reach",.5).floorHalfWidthMetres(),"width consumes actual area");
        check(shaped.section("real-reach",.15).equals(base.section("real-reach",.15)),"neutral gaps preserve unshouldered reaches");
        check(shaped.column(500,600,(x,z)->1000,"host").surfaceY()<1000
                && base.column(500,600,(x,z)->1000,"host").surfaceY()==1000,
                "interior soft wall is indexed beyond endpoint-only bound");
        check(shaped.column(500,200,(x,z)->1000,"host").surfaceY()
                < shaped.column(500,-200,(x,z)->1000,"host").surfaceY(),"asymmetric walls change actual columns");
        double previous=Double.NEGATIVE_INFINITY;
        for(int z=0;z<=1000;z++) {
            double y=shaped.column(500,z,(x,v)->1000,"host").surfaceY();
            check(y>=previous-1e-10,"shoulder does not invert lateral slope"); previous=y;
        }
        var noShoulder = new MetreValleySection("section/no-shoulder","parent",profile.stations().stream()
                .map(s->new MetreValleySection.Station(s.fraction(),s.floorWidthFactor(),s.leftWallFactor(),s.rightWallFactor(),
                        MetreValleySection.Shoulder.none(),MetreValleySection.Shoulder.none())).toList());
        var bare = base.withSections(Map.of("real-reach",noShoulder));
        check(shaped.column(500,250,(x,z)->1000,"host").surfaceY()<bare.column(500,250,(x,z)->1000,"host").surfaceY(),
                "shoulder is an erosion cut, not a decorative label");
        var flatStations = profile.stations().stream()
                .map(s->new MetreValleySection.Station(s.fraction(),s.floorWidthFactor(),s.leftWallFactor(),s.rightWallFactor(),
                        s.leftShoulder().verticalSpanMetres()==0?MetreValleySection.Shoulder.none():
                            new MetreValleySection.Shoulder(s.leftShoulder().riseAboveFloorMetres(),
                                s.leftShoulder().verticalSpanMetres(),0),s.rightShoulder())).toList();
        var flatNetwork = base.withSections(Map.of("real-reach",new MetreValleySection("section/flat","parent",flatStations)));
        previous=Double.NEGATIVE_INFINITY;
        for(int z=0;z<=1000;z++) {
            double y=flatNetwork.column(500,z,(x,v)->1000,"host").surfaceY();
            check(y>=previous-1e-10,"zero-slope shoulder cannot create a spurious lateral dip");previous=y;
        }
        for(double t:new double[]{.2,.45,.55,.8}) {
            var left=shaped.column(t*1000-1e-5,200,(x,z)->1000,"host");
            var right=shaped.column(t*1000+1e-5,200,(x,z)->1000,"host");
            check(Math.abs(left.surfaceY()-right.surfaceY())<1e-3,"station transition is height-continuous");
        }
        check(shaped.withGrades(Map.of("real-reach",grade("parent"))).sections().equals(shaped.sections()),
                "later longitudinal grades retain cross-sections");
        check(shaped.withSections(Map.of()).sections().isEmpty(),"explicit section replacement can remove proposals");
        rejects(()->base.withSections(Map.of("absent",profile)),"cannot fabricate a reach");
        rejects(()->new MetreValleySection("p","e",List.of(profile.stations().get(2),MetreValleySection.Station.neutral(1))),
                "non-neutral shared port rejected");
        var duplicateGrade=new MetreValleyGrade(profile.processId(),"parent",MetreValleyGrade.Kind.ROCK_BAR_STEPS,grade("parent").knots());
        rejects(()->shaped.withGrades(Map.of("real-reach",duplicateGrade)),"process ID cannot be credited twice across shape paths");
        rejects(()->new MetreValleyNetwork(nodes,reaches,new MetreValleyNetwork.Settings(0,1000,.2,5,4,1),"host",
                Map.of(),Map.of("real-reach",profile)),"index budget cannot truncate wide valley");
        var dryNodes=nodes.stream().map(n->new MetreValleyNetwork.Node(n.id(),n.position(),n.bedY(),
                n.localAreaSquareMetres(),n.rockResistance(),0,n.lateralContrast())).toList();
        var dry=new MetreValleyNetwork(dryNodes,reaches,settings,"host",Map.of(),Map.of("real-reach",profile));
        check(dry.section("real-reach",.5).floorHalfWidthMetres()==0,"factor cannot invent an ice-derived floor without parent ice work");
        check(!shaped.fingerprint().equals(base.fingerprint()),"stations and provenance enter native geometry identity");
    }
    private static MetreValleyNetwork cirqueNetwork(double ice) {
        var nodes=List.of(new MetreValleyNetwork.Node("head",new MetreValleyNetwork.Point(-30,0),1800,10000,.8,ice,0),
                new MetreValleyNetwork.Node("join",new MetreValleyNetwork.Point(0,0),1600,10000,.8,ice,0),
                new MetreValleyNetwork.Node("out",new MetreValleyNetwork.Point(20,40),1500,10000,.8,ice,0));
        var reaches=List.of(new MetreValleyNetwork.Reach("head-route","head","join",List.of(nodes.get(0).position(),nodes.get(1).position())),
                new MetreValleyNetwork.Reach("curved-main","join","out",
                        List.of(nodes.get(1).position(),new MetreValleyNetwork.Point(20,0),nodes.get(2).position())));
        return new MetreValleyNetwork(nodes,reaches,new MetreValleyNetwork.Settings(1000,2100,.03,2,8,100000),"host");
    }
    private static MetreCirquePlacement.Proposal proposal(String id,String parent,String reach,MetreCirquePlacement.Location location,
                                                          double fraction,double side,double setback,double drop,double clearance) {
        return new MetreCirquePlacement.Proposal(id,parent,"frozen-ice-history",reach,location,fraction,side,setback,drop,clearance,
                12,1,8,CirqueMorphology.inherited(.7,.8,.6,.3,.4,.8,.1));
    }
    private static void placedCirques() {
        var network=cirqueNetwork(1);
        var bounds=new StagedMetrePatch.Bounds(-80,-120,200,250);
        var valley=StagedMetrePatch.sample(network,(x,z)->2100,"host",bounds,50000);
        var head=proposal("head-cut","parent","head-route",MetreCirquePlacement.Location.VALLEY_HEAD,0,0,20,40,0);
        var side=proposal("side-cut","parent","curved-main",MetreCirquePlacement.Location.VALLEY_SIDE,.5,-60,0,60,0);
        var high=proposal("high-cut","parent","curved-main",MetreCirquePlacement.Location.HIGH_SIDE,.5,80,0,20,10);
        var result=MetreCirquePlacement.compose(network,"parent",valley,List.of(head,side,high),3,50000,150000);
        var headPlaced=result.placements().stream().filter(p->p.proposal().id().equals(head.id())).findFirst().orElseThrow();
        var sidePlaced=result.placements().stream().filter(p->p.proposal().id().equals(side.id())).findFirst().orElseThrow();
        var highPlaced=result.placements().stream().filter(p->p.proposal().id().equals(high.id())).findFirst().orElseThrow();
        check(headPlaced.cut().xMetres()==-50&&headPlaced.cut().zMetres()==0&&headPlaced.cut().axisRadians()==0,
                "head cut is behind actual headwater and faces its receiving valley");
        check(network.frame("curved-main",.5).position().equals(new MetreValleyNetwork.Point(20,10)),"curved reach uses arc length");
        check(sidePlaced.cut().xMetres()==80&&sidePlaced.cut().zMetres()==10
                && Math.abs(Math.abs(sidePlaced.cut().axisRadians())-Math.PI)<1e-12,
                "side cut axis faces curved receiving port, not a global compass template");
        check(highPlaced.floorClearanceMetres()>=10,"high proposal uses real valley bed clearance");
        check(result.observations().stream().anyMatch(o->o.changedColumns()>0&&o.anchorCutSurvives()),"survival reads composed final columns");
        var headObserved=result.observations().stream().filter(o->o.id().equals(head.id())).findFirst().orElseThrow();
        var path=headObserved.facingPath().orElseThrow();
        double highest=Double.NEGATIVE_INFINITY;
        for(int x=-50;x<=-30;x++)highest=Math.max(highest,result.dry().stagedHeight(x,0));
        check(path.sampledColumns()==21&&path.highestSurfaceY()==highest
                &&path.receivingSurfaceY()==result.dry().stagedHeight(-30,0)
                &&path.maximumRiseAboveAnchorMetres()==Math.max(0,highest-headObserved.finalAnchorY()),
                "opening/lip proxy measures every facing-axis column of the final union");
        var partialBounds=new StagedMetrePatch.Bounds(-55,-5,10,11);
        var partial=StagedMetrePatch.sample(network,(x,z)->2100,"host",partialBounds,110);
        var partialResult=MetreCirquePlacement.compose(network,"parent",partial,List.of(head),1,110,110);
        check(partialResult.observations().get(0).facingPath().isEmpty(),"unobserved receiving port is unknown, not an open or closed cirque");
        check(result.addedRemovalCubicMetres()==result.dry().witness().removedCubicMetres()-valley.witness().removedCubicMetres(),
                "marginal observations sum exact union removal");
        for(int z=-120;z<130;z+=17)for(int x=-80;x<120;x+=13)
            check(result.dry().stagedHeight(x,z)<=valley.stagedHeight(x,z)
                    && result.dry().stagedHostHeight(x,z)==2100,"no wall fill or second host inventory");
        var reverse=MetreCirquePlacement.compose(network,"parent",valley,List.of(high,side,head),3,50000,150000);
        check(reverse.dry().witness().patchFingerprint().equals(result.dry().witness().patchFingerprint()),"proposal enumeration order is irrelevant");
        var twin=proposal("head-twin","parent","head-route",MetreCirquePlacement.Location.VALLEY_HEAD,0,0,20,40,0);
        var overlap=MetreCirquePlacement.compose(network,"parent",valley,List.of(twin,head),2,50000,100000);
        check(overlap.observations().get(1).changedColumns()==0&&overlap.addedRemovalCubicMetres()
                ==overlap.dry().witness().removedCubicMetres()-valley.witness().removedCubicMetres(),"coincident cuts have one deterministic volume owner");
        rejects(()->MetreCirquePlacement.compose(network,"parent",valley,List.of(head,side,high),3,50000,149999),"observation budget rejects incomplete surveys");
        rejects(()->MetreCirquePlacement.compose(network,"other",valley,List.of(head),3,50000,50000),"unrelated parent cannot reuse a cut");
        rejects(()->MetreCirquePlacement.compose(network,"parent",valley,List.of(head,head),3,50000,100000),"duplicate IDs rejected");
        var falseHead=proposal("false-head","parent","curved-main",MetreCirquePlacement.Location.VALLEY_HEAD,0,0,10,20,0);
        rejects(()->MetreCirquePlacement.compose(network,"parent",valley,List.of(falseHead),3,50000,50000),"junction cannot be called a headwater");
        var lowHigh=proposal("low-high","parent","curved-main",MetreCirquePlacement.Location.HIGH_SIDE,.5,80,0,1000,10);
        rejects(()->MetreCirquePlacement.compose(network,"parent",valley,List.of(lowHigh),3,50000,50000),"cut below receiver cannot be called high-side proposal");
        rejects(()->MetreCirquePlacement.compose(cirqueNetwork(0),"parent",valley,List.of(head),3,50000,50000),"no parent ice work cannot create a cirque");
        check(MetreCirquePlacement.compose(network,"parent",valley,List.of(),1,50000,0).dry()==valley,"empty process set preserves original frozen patch");
        var shallow=proposal("shallow","parent","head-route",MetreCirquePlacement.Location.VALLEY_HEAD,0,0,20,5,0);
        var deep=proposal("deep","parent","head-route",MetreCirquePlacement.Location.VALLEY_HEAD,0,0,20,100,0);
        var shallowResult=MetreCirquePlacement.compose(network,"parent",valley,List.of(shallow),1,50000,50000);
        var deepResult=MetreCirquePlacement.compose(network,"parent",valley,List.of(deep),1,50000,50000);
        check(deepResult.dry().stagedHeight(-50,0)<shallowResult.dry().stagedHeight(-50,0)
                &&deepResult.addedRemovalCubicMetres()>shallowResult.addedRemovalCubicMetres(),"shallow/deep parameters affect surviving geometry and stock");
    }
    private static void frozenBatchAndCandidate() {
        var grid=new MetreCatchmentCompiler.Grid(-128,-128,9,9,32);
        var parent=new MetreCatchmentCompiler.Parent("catchment","conditions",grid,4,"shared-out",1200,
                new MetreValleyNetwork.Settings(600,4000,.1,10,512,500000));
        double[] mutableHost={0};
        var compiled=MetreCatchmentCompiler.compile(parent,(x,z)->1500+.5*(z+128)+.001*x*x+mutableHost[0],
                (x,z)->new MetreCatchmentCompiler.Conditions(.6,.8,.1),new MetreCatchmentCompiler.Settings(2048,.01,100,81,1000));
        String reach=compiled.network().reaches().keySet().stream().sorted().filter(id->{
            var p=compiled.network().frame(id,.5).position();return Math.abs(p.x())<100&&Math.abs(p.z())<100;
        }).findFirst().orElseThrow();
        String evidence=compiled.evidence().fingerprint();
        var bounds=new StagedMetrePatch.Bounds(-128,-128,257,257);
        var request=new MetreMountainDryCompiler.Request(bounds,Map.of(reach,grade(evidence)),Map.of(reach,section(evidence)),
                List.of(proposal("real-side",evidence,reach,MetreCirquePlacement.Location.VALLEY_SIDE,.5,12,0,15,0)),70000,4,70000);
        var result=MetreMountainDryCompiler.compile(compiled,request);
        mutableHost[0]=1000;
        var replay=MetreMountainDryCompiler.compile(compiled,request);
        check(replay.dry().witness().equals(result.dry().witness()),"batch reuses frozen host/environment after mutation");
        check(result.network().contributingAreas().equals(compiled.network().contributingAreas())
                &&result.network().reaches().equals(compiled.network().reaches()),"batch cannot duplicate area or move drainage ports");
        check(result.network().section(reach,0).bedY()==compiled.network().section(reach,0).bedY()
                &&result.network().section(reach,1).bedY()==compiled.network().section(reach,1).bedY(),"rock steps retain upstream/downstream beds");
        check(result.erosionSource("measured-source").solidCubicMetres()==result.dry().witness().removedCubicMetres(),
                "only final union is offered as erosion supply");
        var peakRidges=result.peakRidges(new MetrePeakRidgeCompiler.Request(result.dry().witness().patchFingerprint(),
                "same-frozen-ice-history",List.of(),List.of(),List.of(),MetrePeakRidgeObservation.Settings.teaching(70000,1000000),
                70000,1000000,16,16,1000000,1000000,1024));
        check(peakRidges.dry().stagedHeight(0,0)==result.dry().stagedHeight(0,0),"native mountain passes exact frozen ground into crown/crest composition");
        check(peakRidges.dry().witness().removedCubicMetres()==result.dry().witness().removedCubicMetres(),"empty crown/crest stages cannot invent erosion stock");
        check(!peakRidges.dry().witness().patchFingerprint().equals(result.dry().witness().patchFingerprint()),"native process context binds placement/history and observation settings");
        rejects(()->peakRidges.candidate("slot","stale-context",materials(result.dry(),"old-context"),null),"old material identity cannot follow native observation context");
        var old=compiled.stage(bounds,70000);
        var stale=materials(old,"stale");
        rejects(()->result.candidate("slot","candidate",stale,null),"old valley material witness cannot follow altered cirque");
        var candidate=result.candidate("slot/0","native-batch",materials(result.dry(),"native-final"),null);
        check(candidate.dry()==result.dry(),"candidate consumes exact composed patch");
        List<SpatialMetrePlanCompiler.Slot> slots=new ArrayList<>();
        List<SpatialMetrePlanCompiler.Geometry> candidates=new ArrayList<>();
        slots.add(new SpatialMetrePlanCompiler.Slot("slot/0",bounds));candidates.add(candidate);
        for(int i=1;i<5;i++) {
            var b=new StagedMetrePatch.Bounds(-128+i*257,-128,257,257);final int index=i;
            var patch=StagedMetrePatch.sampleFinalDry((x,z)->{
                double h=2000+(index==1?.1*(x-b.minX()):0);return new StagedMetrePatch.DryColumn(h,h);
            },"synthetic-control/"+i,b,70000);
            slots.add(new SpatialMetrePlanCompiler.Slot("slot/"+i,b));
            candidates.add(new SpatialMetrePlanCompiler.Geometry("slot/"+i,"control/"+i,patch,null,materials(patch,"control/"+i)));
        }
        var domain=new SpatialMetrePlanCompiler.Parent("synthetic-domain",new StagedMetrePatch.Bounds(-128,-128,1285,257),
                evidence,"dry-only-no-recharge-claim",slots);
        var frozen=SpatialMetrePlanCompiler.freeze(404,-2048,6144,10000,"batch-deps",
                new SpatialMetrePlanCompiler.Criteria(8,1),List.of(domain),new MetreErosionInventory(List.of(result.erosionSource("stock"))));
        var approval=frozen.compile(candidates);
        check(approval.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"native batch enters complete finite candidate compiler");
        var source=NativeMetreColumnSource.bind(approval.world(),approval.contract(),approval.provider(),approval.bindings());
        check(source.column(0,0).solidTopY()==(int)Math.floor(result.dry().stagedHeight(0,0)),"approved consumer receives exact batch column");
        rejects(()->MetreMountainDryCompiler.compile(compiled,new MetreMountainDryCompiler.Request(bounds,Map.of(),
                Map.of(reach,section("wrong-parent")),List.of(),70000,4,0)),"batch sections cannot cite another parent");
        rejects(()->new MetreMountainDryCompiler.Request(bounds,Map.of(),Map.of(),List.of(),66048,4,0),"column budget fails before expensive composition");
    }
    private static SpatialMetreMaterialLedger materials(StagedMetrePatch patch,String id) {
        long columns=(long)patch.bounds().width()*patch.bounds().depth();
        return SpatialMetreMaterialLedger.forPatch(patch,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",id,columns,columns)),List.of());
    }
    private static void check(boolean condition,String label) { assertions++;if(!condition)throw new AssertionError(label); }
    private static void rejects(Runnable action,String label) {
        assertions++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){return;}
        throw new AssertionError(label);
    }
}
